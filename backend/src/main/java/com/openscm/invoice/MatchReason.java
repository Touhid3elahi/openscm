package com.openscm.invoice;

/** Why an invoice line failed the 3-way match. */
public enum MatchReason {
    QTY_EXCEEDS_RECEIVED,
    PRICE_VARIANCE,
    SUPPLIER_MISMATCH,
    CURRENCY_MISMATCH
}
