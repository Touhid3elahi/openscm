package com.openscm.edi;

/** Number of stored EDI messages per direction, transaction set (850, 856, 810, 997) and status. */
public record EdiMessageCount(EdiDirection direction, String transactionSet, EdiStatus status, long count) {
}
