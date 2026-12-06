package com.openscm.edi;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Shared envelope parsing for inbound X12 interchanges (version 002003): splits the text with the separators
 * declared in the ISA segment and checks ISA/GS/ST ... SE/GE/IEA (segment order, one group with one transaction
 * set, functional identifier, version, transaction set id, SE01 segment count and matching control numbers).
 * Never throws on bad input: problems are collected in {@link Parsed#errors()}.
 */
final class X12Envelope {

    static final String GROUP_VERSION = "002003";
    private static final int ISA_LENGTH = 106;
    private static final Pattern CONTROL = Pattern.compile("\\d{9}");
    private static final DateTimeFormatter DATE6 =
            DateTimeFormatter.ofPattern("uuMMdd").withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter DATE8 =
            DateTimeFormatter.ofPattern("uuuuMMdd").withResolverStyle(ResolverStyle.STRICT);

    /**
     * Result of the envelope pass. When {@link #bodyReadable()} is false the transaction body cannot be located
     * and readers must stop; otherwise the body is the segments between {@code st} and {@code se} (exclusive).
     */
    record Parsed(List<String[]> segments, String interchangeControl, int st, int se, boolean bodyReadable,
                  List<String> errors) {
    }

    private X12Envelope() {
    }

    static Parsed parse(String text, String functionalCode, String transactionSet) {
        List<String> errors = new ArrayList<>();
        String input = normalize(text);
        if (!input.startsWith("ISA") || input.length() < ISA_LENGTH) {
            errors.add("File does not start with a complete ISA segment (expected 106 characters)");
            return new Parsed(List.of(), null, -1, -1, false, errors);
        }
        List<String[]> segments = split(input);
        String interchangeControl = null;

        String[] isa = segments.get(0);
        if (isa.length != 17) {
            errors.add("ISA must have 16 elements but has " + (isa.length - 1));
        } else if (CONTROL.matcher(isa[13]).matches()) {
            interchangeControl = isa[13];
        } else {
            errors.add("ISA13 interchange control number must be 9 digits: '" + isa[13] + "'");
        }

        int gs = indexOf(segments, "GS");
        int st = indexOf(segments, "ST");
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
            return new Parsed(segments, interchangeControl, st, se, false, errors);
        }

        checkEnvelope(segments, errors, isa, functionalCode, transactionSet, gs, st, se, ge, iea);
        return new Parsed(segments, interchangeControl, st, se, true, errors);
    }

    /** ST01 of the first ST segment, or null when the text is not a readable X12 interchange. */
    static String transactionSetId(String text) {
        String input = normalize(text);
        if (!input.startsWith("ISA") || input.length() < ISA_LENGTH) {
            return null;
        }
        for (String[] segment : split(input)) {
            if ("ST".equals(segment[0])) {
                return el(segment, 1);
            }
        }
        return null;
    }

    private static void checkEnvelope(List<String[]> segments, List<String> errors, String[] isa,
                                      String functionalCode, String transactionSet,
                                      int gs, int st, int se, int ge, int iea) {
        String[] gsSeg = segments.get(gs);
        String[] stSeg = segments.get(st);
        String[] seSeg = segments.get(se);
        String[] geSeg = segments.get(ge);
        String[] ieaSeg = segments.get(iea);

        if (!functionalCode.equals(el(gsSeg, 1))) {
            errors.add("GS01 functional identifier must be " + functionalCode + " but is '" + el(gsSeg, 1) + "'");
        }
        if (!GROUP_VERSION.equals(el(gsSeg, 8))) {
            errors.add("GS08 version must be " + GROUP_VERSION + " but is '" + el(gsSeg, 8) + "'");
        }
        if (!transactionSet.equals(el(stSeg, 1))) {
            errors.add("ST01 must be " + transactionSet + " but is '" + el(stSeg, 1) + "'");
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

    /** Element {@code index} of a segment (trimmed), or "" when absent. */
    static String el(String[] segment, int index) {
        return index < segment.length ? segment[index].trim() : "";
    }

    static LocalDate parseDate(String raw, String field, List<String> errors) {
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

    static Integer positiveInt(String raw) {
        try {
            int v = Integer.parseInt(raw);
            return v > 0 ? v : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String normalize(String text) {
        return text == null ? "" : text.replace("﻿", "").stripLeading();
    }

    private static List<String[]> split(String input) {
        char elementSeparator = input.charAt(3);
        char terminator = input.charAt(ISA_LENGTH - 1);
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

    private static int indexOf(List<String[]> segments, String id) {
        for (int i = 0; i < segments.size(); i++) {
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
