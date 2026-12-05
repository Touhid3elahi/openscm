package com.openscm.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Published when a goods receipt is posted. {@code fullyReceived} tells listeners whether every
 * line of the purchase order has now been received in full (cumulative over all receipts).
 */
public record GoodsReceiptPosted(
        Long grId,
        String grNo,
        String poNo,
        String actor,
        Instant occurredAt,
        boolean fullyReceived,
        List<Line> lines) {

    /** Quantity received on a PO line by this receipt. */
    public record Line(int poLineNo, String itemCode, BigDecimal receivedQty) {
    }
}
