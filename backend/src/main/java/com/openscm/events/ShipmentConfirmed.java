package com.openscm.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Published by the shipping module when a supplier confirms a shipment (DRAFT -> CONFIRMED) in the portal. Lines are
 * the packed quantities summed per PO line over all packages. receiving turns it into an expected receipt with
 * source PORTAL, exactly like an inbound EDI 856 ({@link AsnReceived}).
 */
public record ShipmentConfirmed(
        Long shipmentId,
        String shipmentNo,
        String poNo,
        String supplierCode,
        LocalDate shipDate,
        String actor,
        Instant occurredAt,
        List<Line> lines) {

    /** Total shipped quantity of one PO line. */
    public record Line(int poLineNo, String itemCode, BigDecimal shippedQty) {
    }
}
