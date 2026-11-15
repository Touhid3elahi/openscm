package com.openscm.masterdata;

import java.time.LocalDateTime;

/** A purchasable / shippable item in master data. */
public record Item(
        Long id,
        String itemCode,
        String name,
        String unitOfMeasure,
        PackagingType packagingType,
        boolean active,
        LocalDateTime createdAt) {
}
