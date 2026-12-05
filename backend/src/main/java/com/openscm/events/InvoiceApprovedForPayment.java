package com.openscm.events;

import java.time.Instant;

/**
 * Published when a supplier invoice is approved for payment, either directly from MATCHED or by releasing a hold
 * ({@code holdReleased}, in which case {@code comment} carries the release justification).
 */
public record InvoiceApprovedForPayment(
        Long invoiceId,
        String invoiceNo,
        String supplierCode,
        String poNo,
        String actor,
        Instant occurredAt,
        boolean holdReleased,
        String comment) {
}
