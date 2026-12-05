package com.openscm.edi;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure-Java writer for an X12 850 (Purchase Order) interchange, version 002003, following the element
 * order of the 850 guideline in the repository root. Segments are terminated with {@code ~} followed by a
 * line feed; elements are separated by {@code *}; the ISA component separator is {@code >}.
 */
final class X12PurchaseOrderWriter {

    private static final String ELEMENT = "*";
    private static final String TERMINATOR = "~";
    private static final String COMPONENT = ">";
    private static final String GROUP_VERSION = "002003";
    private static final String ISA_VERSION = "00200";
    private static final String USAGE_TEST = "T";
    private static final String PURPOSE_ORIGINAL = "00";
    private static final String TYPE_STAND_ALONE = "SA";
    private static final String DATE_REQUESTED_DELIVERY = "002";
    private static final String QUALIFIER_BUYER = "BY";
    private static final String QUALIFIER_SUPPLIER = "SU";
    private static final String QUALIFIER_SHIP_TO = "ST";
    private static final String CODE_LIST_ASSIGNED_BY_BUYER = "92";
    private static final String QUALIFIER_BUYERS_PART = "BP";
    private static final String QUALIFIER_MUTUALLY_DEFINED = "ZZ";
    private static final int REFERENCE_MAX_LENGTH = 30;

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyMMdd");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HHmm");

    /** Sender and receiver of the interchange, plus the control number shared by ISA, GS and ST. */
    record Interchange(String senderId, String receiverId, long controlNumber, LocalDateTime sentAt) {
    }

    /** A party named in an N1 segment: display name and the code assigned by the buyer. */
    record Party(String name, String code) {
    }

    /** One PO1 line. */
    record Line(int lineNo, String itemCode, BigDecimal quantity, String unitOfMeasure, BigDecimal unitPrice) {
    }

    /** Header and lines of one purchase order. */
    record Order(
            String poNo,
            LocalDate orderDate,
            LocalDate requestedDeliveryDate,
            String remarks,
            Party buyer,
            Party supplier,
            Party shipTo,
            List<Line> lines) {
    }

    /** Returns the complete interchange (ISA through IEA) as text. */
    String write(Interchange interchange, Order order) {
        String control = controlNumber(interchange.controlNumber());
        String date = interchange.sentAt().format(DATE);
        String time = interchange.sentAt().format(TIME);

        List<String> segments = new ArrayList<>();
        segments.add(join("ISA", "00", pad("", 10), "00", pad("", 10),
                "ZZ", pad(interchange.senderId(), 15), "ZZ", pad(interchange.receiverId(), 15),
                date, time, "U", ISA_VERSION, control, "0", USAGE_TEST, COMPONENT));
        segments.add(join("GS", "PO", clean(interchange.senderId()), clean(interchange.receiverId()),
                date, time, control, "X", GROUP_VERSION));

        List<String> transaction = new ArrayList<>();
        transaction.add(join("ST", "850", control));
        transaction.add(join("BEG", PURPOSE_ORIGINAL, TYPE_STAND_ALONE, clean(order.poNo()), "",
                order.orderDate().format(DATE)));
        if (hasText(order.remarks())) {
            transaction.add(join("REF", QUALIFIER_MUTUALLY_DEFINED, truncate(clean(order.remarks()), REFERENCE_MAX_LENGTH)));
        }
        if (order.requestedDeliveryDate() != null) {
            transaction.add(join("DTM", DATE_REQUESTED_DELIVERY, order.requestedDeliveryDate().format(DATE)));
        }
        transaction.add(party(QUALIFIER_BUYER, order.buyer()));
        transaction.add(party(QUALIFIER_SUPPLIER, order.supplier()));
        transaction.add(party(QUALIFIER_SHIP_TO, order.shipTo()));
        for (Line line : order.lines()) {
            transaction.add(join("PO1", String.valueOf(line.lineNo()), decimal(line.quantity()),
                    unitCode(line.unitOfMeasure()), decimal(line.unitPrice()), "",
                    QUALIFIER_BUYERS_PART, clean(line.itemCode())));
        }
        transaction.add(join("CTT", String.valueOf(order.lines().size())));
        // SE01 counts every segment from ST through SE, including both of them.
        transaction.add(join("SE", String.valueOf(transaction.size() + 1), control));

        segments.addAll(transaction);
        segments.add(join("GE", "1", control));
        segments.add(join("IEA", "1", control));

        StringBuilder out = new StringBuilder();
        for (String segment : segments) {
            out.append(segment).append(TERMINATOR).append('\n');
        }
        return out.toString();
    }

    private static String party(String qualifier, Party party) {
        return join("N1", qualifier, clean(party.name()), CODE_LIST_ASSIGNED_BY_BUYER, clean(party.code()));
    }

    /** Maps the item master unit codes to X12 unit codes; anything else is passed through. */
    private static String unitCode(String unitOfMeasure) {
        return switch (unitOfMeasure == null ? "" : unitOfMeasure.trim().toUpperCase()) {
            case "" -> "EA";
            case "PCS" -> "PC";
            case "BOX" -> "BX";
            default -> clean(unitOfMeasure).toUpperCase();
        };
    }

    static String controlNumber(long value) {
        return String.format("%09d", value);
    }

    private static String decimal(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private static String join(String... elements) {
        return String.join(ELEMENT, elements);
    }

    /** ISA fixed-width fields: space padded (and truncated) to the given length. */
    private static String pad(String value, int length) {
        String v = clean(value);
        return v.length() > length ? v.substring(0, length) : String.format("%-" + length + "s", v);
    }

    /** Removes characters that are reserved as delimiters in X12 so they cannot break the segment structure. */
    private static String clean(String value) {
        if (value == null) {
            return "";
        }
        return value.replaceAll("[*~>\r\n]", " ").trim();
    }

    private static String truncate(String value, int max) {
        return value.length() > max ? value.substring(0, max) : value;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
