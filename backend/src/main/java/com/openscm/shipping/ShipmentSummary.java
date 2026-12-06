package com.openscm.shipping;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** One row of the shipment list. */
public record ShipmentSummary(
        Long id,
        String shipmentNo,
        String supplierCode,
        String poNo,
        String shipToPlantCode,
        LocalDate shipDate,
        String carrier,
        String trackingNo,
        LocalDate eta,
        ShipmentStatus status,
        String confirmedBy,
        LocalDateTime confirmedAt,
        LocalDateTime createdAt,
        int version,
        int packageCount,
        BigDecimal totalQty) {
}
