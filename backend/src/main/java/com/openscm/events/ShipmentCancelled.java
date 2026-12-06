package com.openscm.events;

import java.time.Instant;

/**
 * Published by the shipping module when a shipment is cancelled. {@code wasConfirmed} tells receiving whether an
 * expected receipt may exist for it (only confirmed shipments create one).
 */
public record ShipmentCancelled(
        Long shipmentId,
        String shipmentNo,
        String poNo,
        String supplierCode,
        boolean wasConfirmed,
        String actor,
        Instant occurredAt) {
}
