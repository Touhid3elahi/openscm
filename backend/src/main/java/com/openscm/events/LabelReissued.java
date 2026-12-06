package com.openscm.events;

import java.time.Instant;

/**
 * Published by the shipping module when a package label is printed again ({@code printCount} >= 2). The first print
 * is not a reissue and publishes nothing.
 */
public record LabelReissued(
        Long shipmentId,
        String shipmentNo,
        Long packageId,
        String packageNo,
        int printCount,
        String actor,
        Instant occurredAt) {
}
