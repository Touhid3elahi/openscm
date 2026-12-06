package com.openscm.purchasing;

/** Number of purchase orders currently in one status. */
public record PurchaseOrderStatusCount(PurchaseOrderStatus status, long count) {
}
