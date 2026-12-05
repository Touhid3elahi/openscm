package com.openscm.invoice;

/** Lifecycle status of a supplier invoice. */
public enum InvoiceStatus {
    RECEIVED,
    MATCHED,
    ON_HOLD,
    APPROVED_FOR_PAYMENT,
    REJECTED
}
