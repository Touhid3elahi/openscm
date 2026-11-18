package com.openscm.masterdata;

import java.time.LocalDateTime;

/** A supplier (trading partner) the buyer sends POs to. */
public record Supplier(
        Long id,
        String supplierCode,
        String name,
        boolean ediEnabled,
        boolean active,
        LocalDateTime createdAt) {
}
