package com.openscm.receiving;

import java.math.BigDecimal;

/** Quantity received against one purchase order line. */
public record GoodsReceiptLine(
        Long id,
        Long grId,
        int poLineNo,
        String itemCode,
        BigDecimal receivedQty) {
}