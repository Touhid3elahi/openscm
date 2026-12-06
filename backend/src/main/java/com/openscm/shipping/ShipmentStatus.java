package com.openscm.shipping;

/** DRAFT -> CONFIRMED | CANCELLED; CONFIRMED -> CANCELLED (only before any goods receipt). */
public enum ShipmentStatus {
    DRAFT,
    CONFIRMED,
    CANCELLED
}
