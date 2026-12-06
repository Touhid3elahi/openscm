package com.openscm.edi;

/** Lifecycle of a stored EDI message. */
public enum EdiStatus {
    GENERATED,
    SENT,
    FAILED,
    /** Inbound file accepted, waiting for downstream processing. */
    RECEIVED,
    /** Inbound file fully processed downstream. */
    PROCESSED
}
