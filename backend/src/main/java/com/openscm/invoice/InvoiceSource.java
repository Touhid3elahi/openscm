package com.openscm.invoice;

/** Where a supplier invoice came from. */
public enum InvoiceSource {
    /** Entered through the API / UI. */
    MANUAL,
    /** Created from an inbound X12 810 (linked via ediMessageId). */
    EDI
}
