package com.openscm.purchasing;

import java.time.Instant;

/** Published when a DRAFT Purchase Order is updated. */
public record PurchaseOrderUpdated(Long poId, String poNo, String actor, Instant occurredAt) {
}
