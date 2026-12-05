package com.openscm.events;

import java.time.Instant;

/** Published when a supplier invoice passes the 3-way match (PO x goods receipts x invoice). */
public record InvoiceMatched(
        Long invoiceId,
        String invoiceNo,
        String supplierCode,
        String poNo,
        String actor,
        Instant occurredAt) {
}
