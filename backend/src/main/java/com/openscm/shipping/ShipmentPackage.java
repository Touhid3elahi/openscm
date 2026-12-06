package com.openscm.shipping;

/** A package of a shipment (carton or master pallet). Lines are loaded separately. */
public record ShipmentPackage(
        Long id,
        Long shipmentId,
        String packageNo,
        PackageType packageType,
        Long parentPackageId,
        int labelPrintCount) {
}
