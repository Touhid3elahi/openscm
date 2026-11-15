package com.openscm.purchasing;

import java.time.Instant;

/** Published when a Purchase Order transitions from DRAFT to SUBMITTED. */
public record PurchaseOrderSubmitted(Long poId, String poNo, String actor, Instant occurredAt) {
}
