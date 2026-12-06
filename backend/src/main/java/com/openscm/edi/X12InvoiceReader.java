package com.openscm.edi;

import static com.openscm.edi.X12Envelope.el;
import static com.openscm.edi.X12Envelope.parseDate;
import static com.openscm.edi.X12Envelope.positiveInt;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Pure-Java reader for an inbound X12 810 (Invoice) interchange, version 002003 (same envelope and separators as
 * the 850 writer and 856 reader; envelope checks in {@link X12Envelope}). Segment order follows the 810 guideline:
 * ISA, GS (IN), ST, BIG, [NTE], [CUR], [REF], N1 loop (N1/N2/N3/N4/REF), [ITD], [DTM], IT1 loop (IT1, IT3, TXI,
 * PID, REF, DTM, ITA), TDS, [TXI], [CAD], [ITA], CTT, SE, GE, IEA.
 *
 * <ul>
 *   <li>BIG01 invoice date, BIG02 invoice number, BIG04 purchase order number.</li>
 *   <li>CUR02 currency (optional; the caller falls back to the PO currency).</li>
 *   <li>N1 with N101 = SE (selling party), SU (supplier) or VN (vendor): N104 is the supplier code.</li>
 *   <li>IT101 PO line number, IT102 quantity, IT103 unit of measure, IT104 unit price, IT106/IT107 pairs with BP
 *       (buyer's part) and PO (must equal BIG04).</li>
 *   <li>TDS01 total invoice amount, X12 type N2 (two implied decimals): it must equal the sum of IT102 x IT104,
 *       each line rounded to the currency scale.</li>
 *   <li>CTT01 number of IT1 segments.</li>
 * </ul>
 * The reader never throws on bad input: every problem is collected in {@link Result#errors()}.
 */
final class X12InvoiceReader {

    static final String TRANSACTION_SET = "810";
    /** Upper bound that keeps the InvoiceReceivedViaEdi event payload within the event publication column. */
    static final int MAX_LINES = 25;

    private static final String FUNCTIONAL_CODE = "IN";
    private static final Set<String> SUPPLIER_QUALIFIERS = Set.of("SE", "SU", "VN");
    private static final int INVOICE_NO_MAX_LENGTH = 22;
    private static final int PO_NO_MAX_LENGTH = 30;
    private static final int SUPPLIER_CODE_MAX_LENGTH = 20;
    private static final int ITEM_CODE_MAX_LENGTH = 48;
    private static final Pattern IMPLIED_DECIMAL = Pattern.compile("\\d{1,18}");
    private static final Pattern CURRENCY = Pattern.compile("[A-Z]{3}");

    /** One IT1 line. {@code poLineNo} is IT101. */
    record Line(int position, int poLineNo, BigDecimal quantity, String unitOfMeasure, BigDecimal unitPrice,
                String buyerPart) {
    }

    /**
     * Parsed invoice. Header fields are best effort when {@link Result#errors()} is not empty. {@code currency}
     * is null when the file has no CUR segment.
     */
    record Invoice(String interchangeControl, String invoiceNo, LocalDate invoiceDate, String poNo,
                   String supplierCode, String currency, BigDecimal totalAmount, List<Line> lines) {
    }

    record Result(Invoice invoice, List<String> errors) {
        boolean ok() {
            return errors.isEmpty();
        }
    }

    Result read(String text) {
        List<String> errors = new ArrayList<>();
        List<Line> lines = new ArrayList<>();
        String invoiceNo = null;
        String poNo = null;
        String supplierCode = null;
        String currency = null;
        LocalDate invoiceDate = null;
        BigDecimal total = null;

        X12Envelope.Parsed envelope = X12Envelope.parse(text, FUNCTIONAL_CODE, TRANSACTION_SET);
        errors.addAll(envelope.errors());
        String interchangeControl = envelope.interchangeControl();
        if (!envelope.bodyReadable()) {
            return new Result(new Invoice(interchangeControl, null, null, null, null, null, null, lines), errors);
        }
        List<String[]> segments = envelope.segments();

        boolean sawBig = false;
        boolean sawTds = false;
        int it1Count = 0;
        Integer ctt = null;
        Set<Integer> lineNos = new HashSet<>();
        List<String[]> it1Segments = new ArrayList<>();
        List<String> it1Where = new ArrayList<>();

        for (int i = envelope.st() + 1; i < envelope.se(); i++) {
            String[] s = segments.get(i);
            String where = "Segment " + (i + 1) + " (" + s[0] + "): ";
            switch (s[0]) {
                case "BIG" -> {
                    if (sawBig) {
                        errors.add(where + "duplicate BIG");
                        break;
                    }
                    sawBig = true;
                    invoiceDate = parseDate(el(s, 1), where + "BIG01 invoice date", errors);
                    invoiceNo = required(el(s, 2), where + "BIG02 invoice number", INVOICE_NO_MAX_LENGTH, errors);
                    poNo = required(el(s, 4), where + "BIG04 purchase order number", PO_NO_MAX_LENGTH, errors);
                }
                case "CUR" -> {
                    String code = el(s, 2).toUpperCase(Locale.ROOT);
                    if (!CURRENCY.matcher(code).matches()) {
                        errors.add(where + "CUR02 currency code must be 3 letters: '" + el(s, 2) + "'");
                    } else {
                        currency = code;
                    }
                }
                case "N1" -> {
                    if (SUPPLIER_QUALIFIERS.contains(el(s, 1))) {
                        String code = el(s, 4);
                        if (code.isEmpty()) {
                            errors.add(where + "N104 supplier code is required for N1*" + el(s, 1));
                        } else if (code.length() > SUPPLIER_CODE_MAX_LENGTH) {
                            errors.add(where + "N104 supplier code is longer than " + SUPPLIER_CODE_MAX_LENGTH);
                        } else if (supplierCode != null && !supplierCode.equals(code)) {
                            errors.add(where + "supplier code '" + code + "' differs from '" + supplierCode + "'");
                        } else {
                            supplierCode = code;
                        }
                    }
                }
                case "IT1" -> {
                    if (sawTds) {
                        errors.add(where + "IT1 must come before TDS");
                    }
                    if (++it1Count == MAX_LINES + 1) {
                        errors.add(where + "more than " + MAX_LINES + " IT1 lines are not supported");
                    }
                    if (it1Count <= MAX_LINES) {
                        it1Segments.add(s);
                        it1Where.add(where);
                    }
                }
                case "TDS" -> {
                    if (sawTds) {
                        errors.add(where + "duplicate TDS");
                        break;
                    }
                    sawTds = true;
                    String raw = el(s, 1);
                    if (IMPLIED_DECIMAL.matcher(raw).matches()) {
                        total = new BigDecimal(raw).movePointLeft(2);
                    } else {
                        errors.add(where + "TDS01 total invoice amount must be digits with 2 implied decimals: '"
                                + raw + "'");
                    }
                }
                case "CTT" -> {
                    try {
                        ctt = Integer.parseInt(el(s, 1));
                    } catch (NumberFormatException ex) {
                        errors.add(where + "CTT01 must be a number: '" + el(s, 1) + "'");
                    }
                }
                default -> {
                    // NTE, REF, N2-N4, ITD, DTM, IT3, TXI, PID, CAD, ITA ... carry no data this reader needs
                }
            }
        }

        if (!sawBig) {
            errors.add("BIG segment is missing");
        }
        if (supplierCode == null) {
            errors.add("No N1 segment with N101 = SE, SU or VN and a supplier code in N104 found");
        }
        for (int n = 0; n < it1Segments.size(); n++) {
            Line line = readLine(n + 1, it1Segments.get(n), it1Where.get(n), poNo, lineNos, errors);
            if (line != null) {
                lines.add(line);
            }
        }
        if (it1Count == 0) {
            errors.add("No IT1 line segments found");
        }
        if (!sawTds) {
            errors.add("TDS segment is missing");
        }
        if (ctt == null) {
            errors.add("CTT segment is missing");
        } else if (ctt != it1Count) {
            errors.add("CTT01 is " + ctt + " but the transaction has " + it1Count + " IT1 segments");
        }
        Invoice invoice =
                new Invoice(interchangeControl, invoiceNo, invoiceDate, poNo, supplierCode, currency, total, lines);
        // Without CUR the currency (and so the rounding scale) is the PO's: the caller checks the total then.
        if (currency != null && lines.size() == it1Count) {
            errors.addAll(checkTotal(invoice, currency));
        }
        return new Result(invoice, errors);
    }

    /**
     * TDS01 must equal the sum of IT102 x IT104 with each line rounded half-up to the currency's scale (the same
     * rule the invoice module uses for line amounts). Returns the error, or an empty list.
     */
    static List<String> checkTotal(Invoice invoice, String currency) {
        if (invoice.totalAmount() == null || invoice.lines().isEmpty()) {
            return List.of();
        }
        int scale = scaleOf(currency);
        BigDecimal sum = invoice.lines().stream()
                .map(l -> l.quantity().multiply(l.unitPrice()).setScale(scale, RoundingMode.HALF_UP))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (sum.compareTo(invoice.totalAmount()) == 0) {
            return List.of();
        }
        return List.of("TDS01 total " + invoice.totalAmount().toPlainString() + " does not equal the sum of IT1 "
                + "quantity x unit price " + sum.toPlainString() + " " + currency);
    }

    private static int scaleOf(String currency) {
        try {
            return Math.max(Currency.getInstance(currency).getDefaultFractionDigits(), 0);
        } catch (IllegalArgumentException ex) {
            return 2;
        }
    }

    private static Line readLine(int position, String[] s, String where, String poNo, Set<Integer> lineNos, List<String> errors) {
        int before = errors.size();
        Integer poLineNo = positiveInt(el(s, 1));
        if (poLineNo == null) {
            errors.add(where + "IT101 PO line number must be a positive whole number: '" + el(s, 1) + "'");
        } else if (!lineNos.add(poLineNo)) {
            errors.add(where + "duplicate PO line " + poLineNo);
        }
        BigDecimal qty = decimal(el(s, 2), where + "IT102 quantity", 14, false, errors);
        String uom = el(s, 3);
        if (uom.isEmpty()) {
            errors.add(where + "IT103 unit of measure is required");
        }
        BigDecimal price = decimal(el(s, 4), where + "IT104 unit price", 15, true, errors);
        String buyerPart = null;
        for (int e = 6; e + 1 < s.length; e += 2) {
            String qualifier = s[e].trim();
            String value = s[e + 1].trim();
            if ("BP".equals(qualifier) && !value.isEmpty()) {
                if (value.length() > ITEM_CODE_MAX_LENGTH) {
                    errors.add(where + "buyer part number is longer than " + ITEM_CODE_MAX_LENGTH);
                } else {
                    buyerPart = value;
                }
            } else if ("PO".equals(qualifier) && poNo != null && !value.isEmpty() && !value.equals(poNo)) {
                errors.add(where + "purchase order " + value + " differs from BIG04 " + poNo
                        + " (one purchase order per invoice)");
            }
        }
        if (errors.size() > before || poLineNo == null || qty == null || price == null) {
            return null;
        }
        return new Line(position, poLineNo, qty, uom, price, buyerPart);
    }

    private static BigDecimal decimal(String raw, String field, int integerDigits, boolean allowZero,
                                      List<String> errors) {
        try {
            BigDecimal value = new BigDecimal(raw);
            if (value.signum() < 0 || (!allowZero && value.signum() == 0)) {
                errors.add(field + " must be " + (allowZero ? "zero or more" : "greater than zero") + ": '" + raw + "'");
                return null;
            }
            BigDecimal stripped = value.stripTrailingZeros();
            if (stripped.scale() > 4 || stripped.precision() - stripped.scale() > integerDigits) {
                errors.add(field + " allows at most " + integerDigits + " integer and 4 decimal digits: '" + raw + "'");
                return null;
            }
            return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
        } catch (NumberFormatException ex) {
            errors.add(field + " is not a number: '" + raw + "'");
            return null;
        }
    }

    private static String required(String value, String field, int max, List<String> errors) {
        if (value.isEmpty()) {
            errors.add(field + " is required");
            return null;
        }
        if (value.length() > max) {
            errors.add(field + " is longer than " + max);
        }
        return value;
    }
}
