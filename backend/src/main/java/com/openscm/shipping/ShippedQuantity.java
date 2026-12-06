package com.openscm.shipping;

import java.math.BigDecimal;

/** Quantity of a PO line on one (confirmed) shipment. */
record ShippedQuantity(String shipmentNo, int poLineNo, BigDecimal qty) {
}
