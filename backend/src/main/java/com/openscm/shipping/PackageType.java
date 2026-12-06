package com.openscm.shipping;

/**
 * SINGLE = lines of exactly one item; MIXED = lines of at least two different items; MASTER = a pallet that holds
 * only child SINGLE/MIXED packages and has no lines of its own.
 */
public enum PackageType {
    SINGLE,
    MIXED,
    MASTER
}
