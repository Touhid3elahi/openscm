package com.openscm.purchasing;

import java.time.Instant;

/** Published when goods receipts move an approved Purchase Order to PARTIALLY_RECEIVED or RECEIVED. */
public record PurchaseOrderReceiptStatusChanged(
        Long poId,
        String poNo,
        PurchaseOrderStatus fromStatus,
        PurchaseOrderStatus toStatus,
        String grNo,
        String actor,
        Instant occurredAt) {
}
