package com.openscm.purchasing;

import java.time.Instant;

/** Published when a SUBMITTED Purchase Order is approved. */
public record PurchaseOrderApproved(Long poId, String poNo, String actor, Instant occurredAt, String comment) {
}
