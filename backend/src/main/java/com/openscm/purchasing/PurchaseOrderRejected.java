package com.openscm.purchasing;

import java.time.Instant;

/** Published when a SUBMITTED Purchase Order is rejected. */
public record PurchaseOrderRejected(Long poId, String poNo, String actor, Instant occurredAt, String comment) {
}
