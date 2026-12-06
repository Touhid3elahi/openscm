package com.openscm.shipping;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Shipment header (supplier ship confirmation / ASN from the portal). */
public record Shipment(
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
        Integer receiptsAtConfirm,
        String confirmedBy,
        LocalDateTime confirmedAt,
        String cancelledBy,
        LocalDateTime cancelledAt,
        String createdBy,
        LocalDateTime createdAt,
        String updatedBy,
        LocalDateTime updatedAt,
        int version) {
}
