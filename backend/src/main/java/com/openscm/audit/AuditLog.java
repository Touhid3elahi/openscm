package com.openscm.audit;

import java.time.Instant;
import java.time.LocalDateTime;

/** Append-only audit log entry recorded from domain events. */
public record AuditLog(
        Long id,
        String eventType,
        String entityType,
        Long entityId,
        String entityKey,
        String actor,
        Instant occurredAt,
        String payload,
        LocalDateTime createdAt) {
}
