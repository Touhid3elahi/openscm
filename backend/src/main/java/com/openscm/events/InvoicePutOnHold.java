package com.openscm.events;

import java.time.Instant;
import java.util.List;

/** Published when a supplier invoice fails the 3-way match; {@code reasons} lists the distinct reason codes. */
public record InvoicePutOnHold(
        Long invoiceId,
        String invoiceNo,
        String supplierCode,
        String poNo,
        String actor,
        Instant occurredAt,
        List<String> reasons) {
}
