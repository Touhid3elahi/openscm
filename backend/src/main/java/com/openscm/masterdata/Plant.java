package com.openscm.masterdata;

import java.time.LocalDateTime;

/** A buyer plant or warehouse location. */
public record Plant(
        Long id,
        String plantCode,
        String name,
        String address,
        boolean active,
        LocalDateTime createdAt) {
}
