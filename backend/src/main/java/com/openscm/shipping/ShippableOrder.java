package com.openscm.shipping;

import java.util.List;

/** What can still be shipped against a purchase order (feeds the new-shipment form). */
public record ShippableOrder(
        String poNo,
        String supplierCode,
        String shipToPlantCode,
        String poStatus,
        boolean shippable,
        List<ShippableLine> lines) {
}
