package com.openscm.edi;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Pure-Java reader for an inbound X12 856 (Ship Notice/Manifest) interchange, version 002003. Expected
 * segment order: ISA, GS, ST, BSN, [DTM], HL (S), HL (O), PRF, HL (I), LIN, SN1 (items repeat), CTT, SE, GE, IEA.
 * Separators are taken from the ISA segment. The reader never throws on bad input: every problem is
 * collected as a readable message in {@link Result#errors()}.
 */
final class X12AsnReader {

    static final String TRANSACTION_SET = "856";
    /** Upper bound that keeps the AsnReceived event payload within the event publication column. */
    static final int MAX_ITEMS = 25;

    private static final int ISA_LENGTH = 106;
    private static final String GROUP_VERSION = "002003";
    private static final String FUNCTIONAL_CODE = "SH";
    private static final String QUALIFIER_BUYERS_PART = "BP";
    private static final String DATE_SHIPPED = "011";
    private static final int ID_MAX_LENGTH = 30;
    private static final int ITEM_CODE_MAX_LENGTH = 48;
    private static final Pattern CONTROL = Pattern.compile("\\d{9}");
    private static final DateTimeFormatter DATE6 =
            DateTimeFormatter.ofPattern("uuMMdd").withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter DATE8 =
            DateTimeFormatter.ofPattern("uuuuMMdd").withResolverStyle(ResolverStyle.STRICT);

    /** One item-level (HL I) line. {@code poLineNo} / {@code itemCode} may be null but never both. */
    record Line(int position, Integer poLineNo, String itemCode, BigDecimal shippedQty) {
    }

    /** Parsed ASN. Header fields are best effort when {@link Result#errors()} is not empty. */
    record Asn(String interchangeControl, String shipmentId, LocalDate shipDate, String poNo, List<Line> lines) {
    }

    record Result(Asn asn, List<String> errors) {
        boolean ok() {
            return errors.isEmpty();
        }
    }

    /** Mutable item under construction while walking the segments. */
    private static final class ItemDraft {
        final int position;
        String itemCode;
        Integer lineId;
        Integer snLineId;
        BigDecimal qty;

        ItemDraft(int position) {
            this.position = position;
        }
    }

    Result read(String text) {
        List<String> errors = new ArrayList<>();
        List<Line> lines = new ArrayList<>();
        String interchangeControl = null;
        String shipmentId = null;
        String poNo = null;
        LocalDate shipDate = null;

        String input = text == null ? "" : text.replace("﻿", "").stripLeading();
        if (!input.startsWith("ISA") || input.length() < ISA_LENGTH) {
            errors.add("File does not start with a complete ISA segment (expected 106 characters)");
            return new Result(new Asn(null, null, null, null, lines), errors);
        }
        char elementSeparator = input.charAt(3);
        char terminator = input.charAt(ISA_LENGTH - 1);
        List<String[]> segments = split(input, elementSeparator, terminator);

        String[] isa = segments.get(0);
        if (isa.length != 17) {
            errors.add("ISA must have 16 elements but has " + (isa.length - 1));
        } else if (CONTROL.matcher(isa[13]).matches()) {
            interchangeControl = isa[13];
        } else {
            errors.add("ISA13 interchange control number must be 9 digits: '" + isa[13] + "'");
        }

        int gs = indexOf(segments, "GS", 0);
        int st = indexOf(segments, "ST", 0);
        int se = lastIndexOf(segments, "SE");
        int ge = lastIndexOf(segments, "GE");
        int iea = lastIndexOf(segments, "IEA");
        if (gs != 1 || st != 2) {
            errors.add("Expected segment order ISA, GS, ST at the start of the interchange");
        }
        if (iea != segments.size() - 1 || ge != segments.size() - 2 || se != segments.size() - 3) {
            errors.add("Expected segment order SE, GE, IEA at the end of the interchange");
        }
        if (count(segments, "ST") != 1 || count(segments, "GS") != 1) {
            errors.add("Exactly one functional group with one transaction set is supported");
        }
        if (!errors.isEmpty() && (gs != 1 || st != 2 || se < 0 || ge < 0 || iea < 0)) {
            return new Result(new Asn(interchangeControl, null, null, null, lines), errors);
        }

        checkEnvelope(segments, errors, isa, gs, st, se, ge, iea);

        // Transaction body between ST and SE.
        String currentLevel = null;
        ItemDraft item = null;
        Set<String> orderNumbers = new HashSet<>();
        Set<String> lineKeys = new HashSet<>();
        boolean sawBsn = false;
        boolean sawOrderLevel = false;
        int hlCount = 0;
        int itemCount = 0;
        Integer ctt = null;

        for (int i = st + 1; i < se; i++) {
            String[] s = segments.get(i);
            String where = "Segment " + (i + 1) + " (" + s[0] + "): ";
            switch (s[0]) {
                case "BSN" -> {
                    if (sawBsn) {
                        errors.add(where + "duplicate BSN");
                        break;
                    }
                    sawBsn = true;
                    shipmentId = el(s, 2);
                    if (shipmentId.isEmpty()) {
                        errors.add(where + "BSN02 shipment identification is required");
                        shipmentId = null;
                    } else if (shipmentId.length() > ID_MAX_LENGTH) {
                        errors.add(where + "BSN02 shipment identification is longer than " + ID_MAX_LENGTH);
                    }
                    shipDate = parseDate(el(s, 3), where + "BSN03", errors);
                }
                case "DTM" -> {
                    if (DATE_SHIPPED.equals(el(s, 1))) {
                        LocalDate d = parseDate(el(s, 2), where + "DTM02", errors);
                        if (d != null) {
                            shipDate = d;
                        }
                    }
                }
                case "HL" -> {
                    hlCount++;
                    finishItem(item, lines, lineKeys, errors);
                    item = null;
                    currentLevel = el(s, 3);
                    if (el(s, 1).isEmpty()) {
                        errors.add(where + "HL01 hierarchical id number is required");
                    }
                    if ("O".equals(currentLevel)) {
                        sawOrderLevel = true;
                    } else if ("I".equals(currentLevel)) {
                        if (++itemCount > MAX_ITEMS) {
                            if (itemCount == MAX_ITEMS + 1) {
                                errors.add(where + "more than " + MAX_ITEMS + " item lines are not supported");
                            }
                        } else {
                            item = new ItemDraft(itemCount);
                        }
                    }
                }
                case "PRF" -> {
                    if (!"O".equals(currentLevel)) {
                        errors.add(where + "PRF must follow an order-level HL segment");
                        break;
                    }
                    String po = el(s, 1);
                    if (po.isEmpty()) {
                        errors.add(where + "PRF01 purchase order number is required");
                    } else if (po.length() > ID_MAX_LENGTH) {
                        errors.add(where + "PRF01 purchase order number is longer than " + ID_MAX_LENGTH);
                    } else {
                        orderNumbers.add(po);
                        poNo = poNo == null ? po : poNo;
                    }
                }
                case "LIN" -> {
                    if (item == null) {
                        if (itemCount <= MAX_ITEMS) {
                            errors.add(where + "LIN must follow an item-level HL segment");
                        }
                        break;
                    }
                    item.lineId = positiveInt(el(s, 1));
                    for (int e = 2; e + 1 < s.length; e += 2) {
                        if (QUALIFIER_BUYERS_PART.equals(s[e]) && !s[e + 1].isBlank()) {
                            item.itemCode = s[e + 1].trim();
                        }
                    }
                    if (item.itemCode != null && item.itemCode.length() > ITEM_CODE_MAX_LENGTH) {
                        errors.add(where + "buyer part number is longer than " + ITEM_CODE_MAX_LENGTH);
                    }
                }
                case "SN1" -> {
                    if (item == null) {
                        if (itemCount <= MAX_ITEMS) {
                            errors.add(where + "SN1 must follow an item-level HL segment");
                        }
                        break;
                    }
                    item.snLineId = positiveInt(el(s, 1));
                    item.qty = parseQty(el(s, 2), where + "SN102", errors);
                }
                case "CTT" -> {
                    try {
                        ctt = Integer.parseInt(el(s, 1));
                    } catch (NumberFormatException ex) {
                        errors.add(where + "CTT01 must be a number: '" + el(s, 1) + "'");
                    }
                }
                default -> {
                    // ST, TD1, TD5, REF, N1 ... carry no data this reader needs
                }
            }
        }
        finishItem(item, lines, lineKeys, errors);

        if (!sawBsn) {
            errors.add("BSN segment is missing");
        }
        if (!sawOrderLevel || orderNumbers.isEmpty()) {
            errors.add("No order-level HL with a PRF purchase order number found");
        }
        if (orderNumbers.size() > 1) {
            errors.add("More than one purchase order in one ASN is not supported: " + orderNumbers);
        }
        if (itemCount == 0) {
            errors.add("No item-level HL segments found");
        }
        if (ctt == null) {
            errors.add("CTT segment is missing");
        } else if (ctt != hlCount && ctt != itemCount) {
            errors.add("CTT01 is " + ctt + " but the transaction has " + hlCount + " HL segments ("
                    + itemCount + " item lines)");
        }

        return new Result(new Asn(interchangeControl, shipmentId, shipDate, poNo, lines), errors);
    }

    private static void checkEnvelope(
            List<String[]> segments, List<String> errors, String[] isa, int gs, int st, int se, int ge, int iea) {
        String[] gsSeg = segments.get(gs);
        String[] stSeg = segments.get(st);
        String[] seSeg = segments.get(se);
        String[] geSeg = segments.get(ge);
        String[] ieaSeg = segments.get(iea);

        if (!FUNCTIONAL_CODE.equals(el(gsSeg, 1))) {
            errors.add("GS01 functional identifier must be " + FUNCTIONAL_CODE + " but is '" + el(gsSeg, 1) + "'");
        }
        if (!GROUP_VERSION.equals(el(gsSeg, 8))) {
            errors.add("GS08 version must be " + GROUP_VERSION + " but is '" + el(gsSeg, 8) + "'");
        }
        if (!TRANSACTION_SET.equals(el(stSeg, 1))) {
            errors.add("ST01 must be " + TRANSACTION_SET + " but is '" + el(stSeg, 1) + "'");
        }
        int actualSegments = se - st + 1;
        if (!String.valueOf(actualSegments).equals(el(seSeg, 1))) {
            errors.add("SE01 segment count is '" + el(seSeg, 1) + "' but the transaction set has "
                    + actualSegments + " segments (ST through SE)");
        }
        if (!el(stSeg, 2).equals(el(seSeg, 2))) {
            errors.add("ST02 '" + el(stSeg, 2) + "' does not match SE02 '" + el(seSeg, 2) + "'");
        }
        if (!el(gsSeg, 6).equals(el(geSeg, 2))) {
            errors.add("GS06 '" + el(gsSeg, 6) + "' does not match GE02 '" + el(geSeg, 2) + "'");
        }
        if (!"1".equals(el(geSeg, 1))) {
            errors.add("GE01 must be 1 (one transaction set) but is '" + el(geSeg, 1) + "'");
        }
        if (isa.length > 13 && !isa[13].equals(el(ieaSeg, 2))) {
            errors.add("ISA13 '" + isa[13] + "' does not match IEA02 '" + el(ieaSeg, 2) + "'");
        }
        if (!"1".equals(el(ieaSeg, 1))) {
            errors.add("IEA01 must be 1 (one functional group) but is '" + el(ieaSeg, 1) + "'");
        }
    }

    private static void finishItem(ItemDraft item, List<Line> lines, Set<String> keys, List<String> errors) {
        if (item == null) {
            return;
        }
        String where = "Item line " + item.position + ": ";
        Integer poLineNo = item.snLineId != null ? item.snLineId : item.lineId;
        if (poLineNo == null && item.itemCode == null) {
            errors.add(where + "needs a PO line number (SN101/LIN01) or a buyer part number (LIN BP)");
        }
        if (item.qty == null) {
            errors.add(where + "SN1 shipped quantity is missing");
        }
        if (poLineNo == null && item.itemCode == null || item.qty == null) {
            return;
        }
        String key = poLineNo != null ? "L" + poLineNo : "I" + item.itemCode;
        if (!keys.add(key)) {
            errors.add(where + "duplicate reference to " + (poLineNo != null ? "PO line " + poLineNo : "item " + item.itemCode));
            return;
        }
        lines.add(new Line(item.position, poLineNo, item.itemCode, item.qty));
    }

    private static BigDecimal parseQty(String raw, String field, List<String> errors) {
        try {
            BigDecimal qty = new BigDecimal(raw);
            if (qty.signum() <= 0) {
                errors.add(field + " shipped quantity must be greater than zero: '" + raw + "'");
                return null;
            }
            BigDecimal stripped = qty.stripTrailingZeros();
            if (stripped.scale() > 4 || stripped.precision() - stripped.scale() > 14) {
                errors.add(field + " shipped quantity allows at most 14 integer and 4 decimal digits: '" + raw + "'");
                return null;
            }
            return qty.scale() < 0 ? qty.setScale(0) : qty;
        } catch (NumberFormatException ex) {
            errors.add(field + " shipped quantity is not a number: '" + raw + "'");
            return null;
        }
    }

    private static LocalDate parseDate(String raw, String field, List<String> errors) {
        try {
            if (raw.length() == 6) {
                return LocalDate.parse(raw, DATE6);
            }
            if (raw.length() == 8) {
                return LocalDate.parse(raw, DATE8);
            }
        } catch (java.time.DateTimeException ex) {
            // reported below
        }
        errors.add(field + " must be a date as YYMMDD or CCYYMMDD: '" + raw + "'");
        return null;
    }

    private static Integer positiveInt(String raw) {
        try {
            int v = Integer.parseInt(raw);
            return v > 0 ? v : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static List<String[]> split(String input, char elementSeparator, char terminator) {
        List<String[]> segments = new ArrayList<>();
        String elementRegex = Pattern.quote(String.valueOf(elementSeparator));
        for (String raw : input.split(Pattern.quote(String.valueOf(terminator)), -1)) {
            String segment = raw.strip();
            if (!segment.isEmpty()) {
                segments.add(segment.split(elementRegex, -1));
            }
        }
        return segments;
    }

    private static String el(String[] segment, int index) {
        return index < segment.length ? segment[index].trim() : "";
    }

    private static int indexOf(List<String[]> segments, String id, int from) {
        for (int i = from; i < segments.size(); i++) {
            if (segments.get(i)[0].equals(id)) {
                return i;
            }
        }
        return -1;
    }

    private static int lastIndexOf(List<String[]> segments, String id) {
        for (int i = segments.size() - 1; i >= 0; i--) {
            if (segments.get(i)[0].equals(id)) {
                return i;
            }
        }
        return -1;
    }

    private static int count(List<String[]> segments, String id) {
        return (int) segments.stream().filter(s -> s[0].equals(id)).count();
    }
}
