package com.openscm.events;

import java.time.Instant;

/**
 * Published by the invoice module once the supplier invoice for an inbound 810 exists. {@code invoiceStatus} is
 * the 3-way match outcome (MATCHED or ON_HOLD).
 */
public record EdiInvoiceProcessed(
        Long messageId,
        Long invoiceId,
        String invoiceNo,
        String supplierCode,
        String poNo,
        String invoiceStatus,
        String actor,
        Instant occurredAt) {
}
