package com.openscm.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Published by the edi module when an inbound X12 856 (ASN) passed validation. Lines identify the PO line by
 * {@code poLineNo} and/or {@code itemCode} (at least one is present).
 */
public record AsnReceived(
        Long messageId,
        String poNo,
        String shipmentId,
        LocalDate shipDate,
        String actor,
        Instant occurredAt,
        List<Line> lines) {

    /** One shipped line of the ASN. */
    public record Line(Integer poLineNo, String itemCode, BigDecimal shippedQty) {
    }
}
