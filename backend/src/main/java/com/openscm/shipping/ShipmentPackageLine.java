package com.openscm.shipping;

import java.math.BigDecimal;

/** Quantity of one PO line packed into a package. */
public record ShipmentPackageLine(Long id, Long packageId, int poLineNo, String itemCode, BigDecimal qty) {
}
