package com.openscm.events;

import java.time.Instant;

/** Published when an ON_HOLD supplier invoice is rejected; {@code comment} carries the justification. */
public record InvoiceRejected(
        Long invoiceId,
        String invoiceNo,
        String supplierCode,
        String poNo,
        String actor,
        Instant occurredAt,
        String comment) {
}
