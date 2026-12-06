package com.openscm.shipping;

import java.math.BigDecimal;

/**
 * Shipping progress of one PO line: {@code inTransit} = quantity on CONFIRMED shipments not received yet;
 * {@code remaining} = ordered - received - inTransit (never negative).
 */
public record ShippableLine(
        int poLineNo,
        String itemCode,
        BigDecimal orderedQty,
        BigDecimal receivedQty,
        BigDecimal inTransitQty,
        BigDecimal remainingQty) {
}
