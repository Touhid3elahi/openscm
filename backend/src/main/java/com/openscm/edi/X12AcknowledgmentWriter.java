package com.openscm.edi;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure-Java writer for an X12 997 (Functional Acknowledgment) interchange, version 002003, acknowledging one
 * functional group with one transaction set. Same separators as the 850 writer: elements {@code *}, segments
 * {@code ~} plus a line feed, ISA component separator {@code >}. AK3/AK4 segment/element detail is not written.
 */
final class X12AcknowledgmentWriter {

    static final String TRANSACTION_SET = "997";
    private static final String ELEMENT = "*";
    private static final String TERMINATOR = "~";
    private static final String COMPONENT = ">";
    private static final String GROUP_VERSION = "002003";
    private static final String ISA_VERSION = "00200";
    private static final String USAGE_TEST = "T";
    private static final String FUNCTIONAL_ACK = "FA";

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyMMdd");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HHmm");

    /** AK501 / AK901 acknowledgment code. */
    enum Code {
        /** Accepted. */
        A,
        /** Accepted, but errors were noted (an ASN with EXCEPTION lines). */
        E,
        /** Rejected. */
        R
    }

    /**
     * What is acknowledged: the inbound GS01 functional identifier and GS06 group control number (AK1), the
     * inbound ST01 transaction set id and ST02 control number (AK2), and the outcome.
     */
    record Acknowledged(String functionalId, String groupControl, String transactionSetId, String transactionControl,
                        Code code) {
    }

    /** Returns the complete interchange (ISA through IEA) as text; one control number for ISA13/GS06/ST02. */
    String write(X12PurchaseOrderWriter.Interchange interchange, Acknowledged ack) {
        String control = X12PurchaseOrderWriter.controlNumber(interchange.controlNumber());
        String date = interchange.sentAt().format(DATE);
        String time = interchange.sentAt().format(TIME);

        List<String> segments = new ArrayList<>();
        segments.add(join("ISA", "00", pad("", 10), "00", pad("", 10),
                "ZZ", pad(interchange.senderId(), 15), "ZZ", pad(interchange.receiverId(), 15),
                date, time, "U", ISA_VERSION, control, "0", USAGE_TEST, COMPONENT));
        segments.add(join("GS", FUNCTIONAL_ACK, clean(interchange.senderId()), clean(interchange.receiverId()),
                date, time, control, "X", GROUP_VERSION));

        List<String> transaction = new ArrayList<>();
        transaction.add(join("ST", TRANSACTION_SET, control));
        transaction.add(join("AK1", clean(ack.functionalId()), clean(ack.groupControl())));
        transaction.add(join("AK2", clean(ack.transactionSetId()), clean(ack.transactionControl())));
        transaction.add(join("AK5", ack.code().name()));
        // AK9: group code, transaction sets included, received, accepted (E counts as accepted).
        String accepted = ack.code() == Code.R ? "0" : "1";
        transaction.add(join("AK9", ack.code().name(), "1", "1", accepted));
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

    /** AK501 of a stored 997, or null when the text has no AK5 segment. */
    static Code codeOf(String payload) {
        if (payload == null) {
            return null;
        }
        for (String segment : payload.split(TERMINATOR)) {
            String[] elements = segment.strip().split("\\" + ELEMENT, -1);
            if (elements.length > 1 && "AK5".equals(elements[0])) {
                try {
                    return Code.valueOf(elements[1].trim());
                } catch (IllegalArgumentException ex) {
                    return null;
                }
            }
        }
        return null;
    }

    private static String join(String... elements) {
        return String.join(ELEMENT, elements);
    }

    private static String pad(String value, int length) {
        String v = clean(value);
        return v.length() > length ? v.substring(0, length) : String.format("%-" + length + "s", v);
    }

    private static String clean(String value) {
        if (value == null) {
            return "";
        }
        return value.replaceAll("[*~>\r\n]", " ").trim();
    }
}
