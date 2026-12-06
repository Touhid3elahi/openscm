package com.openscm.events;

import java.time.Instant;

/**
 * An inbound ASN could not be processed (malformed file, unknown/non-receivable PO, duplicate shipment).
 * {@code poNo} and {@code shipmentId} are null when they could not be read from the file.
 */
public record AsnProcessingFailed(
        Long messageId,
        String poNo,
        String shipmentId,
        String reason,
        String actor,
        Instant occurredAt) {
}
