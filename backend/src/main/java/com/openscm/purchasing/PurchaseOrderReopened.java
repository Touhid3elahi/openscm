package com.openscm.purchasing;

import java.time.Instant;

/** Published when a REJECTED Purchase Order is reopened for edit (back to DRAFT). */
public record PurchaseOrderReopened(Long poId, String poNo, String actor, Instant occurredAt) {
}
