package com.openscm.events;

import java.time.Instant;

/** Published by receiving once the expected receipt for an {@link AsnReceived} exists. */
public record AsnProcessed(
        Long messageId,
        Long expectedReceiptId,
        String poNo,
        String shipmentId,
        int exceptionLineCount,
        String actor,
        Instant occurredAt) {
}
