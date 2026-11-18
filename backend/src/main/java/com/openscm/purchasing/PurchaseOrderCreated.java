package com.openscm.purchasing;

import java.time.Instant;

/** Published when a new Purchase Order is created in DRAFT status. */
public record PurchaseOrderCreated(Long poId, String poNo, String actor, Instant occurredAt) {
}
