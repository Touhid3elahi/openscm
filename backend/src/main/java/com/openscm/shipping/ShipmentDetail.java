package com.openscm.shipping;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Shipment with its packages (tree via parentPackageId) and the packed quantity per PO line. */
public record ShipmentDetail(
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
        String cancelledBy,
        LocalDateTime cancelledAt,
        String createdBy,
        LocalDateTime createdAt,
        String updatedBy,
        LocalDateTime updatedAt,
        int version,
        List<PackageView> packages,
        List<LineTotal> lineTotals) {

    /** A package with its lines; {@code childCount} is the number of packages inside a MASTER. */
    public record PackageView(
            Long id,
            String packageNo,
            PackageType packageType,
            Long parentPackageId,
            int labelPrintCount,
            int childCount,
            List<ShipmentPackageLine> lines) {
    }

    /** Total packed quantity of one PO line over all packages. */
    public record LineTotal(int poLineNo, String itemCode, BigDecimal qty) {
    }
}
