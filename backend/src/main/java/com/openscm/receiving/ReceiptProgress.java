package com.openscm.receiving;

import java.math.BigDecimal;
import java.util.List;

import com.openscm.purchasing.PurchaseOrderStatus;

/** Ordered / received / remaining quantities per line of a purchase order. */
public record ReceiptProgress(String poNo, PurchaseOrderStatus status, List<Line> lines) {

    public record Line(
            int poLineNo,
            String itemCode,
            BigDecimal orderedQty,
            BigDecimal receivedQty,
            BigDecimal remainingQty) {
    }
}