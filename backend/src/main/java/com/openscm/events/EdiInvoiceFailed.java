package com.openscm.events;

import java.time.Instant;

/**
 * An inbound 810 could not be turned into a supplier invoice: published by edi for rejected files (malformed,
 * unknown/non-invoiceable PO, duplicate invoice number) and by the invoice module when creation fails later.
 * {@code invoiceNo}, {@code supplierCode} and {@code poNo} are null when they could not be read from the file.
 */
public record EdiInvoiceFailed(
        Long messageId,
        String invoiceNo,
        String supplierCode,
        String poNo,
        String reason,
        String actor,
        Instant occurredAt) {
}
