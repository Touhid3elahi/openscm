package com.openscm.purchasing;

/** Lifecycle status of a Purchase Order. */
public enum PurchaseOrderStatus {
    DRAFT,
    SUBMITTED,
    APPROVED,
    REJECTED,
    PARTIALLY_RECEIVED,
    RECEIVED
}
