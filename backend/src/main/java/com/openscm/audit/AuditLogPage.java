package com.openscm.audit;

import java.util.List;

/** Paginated list of audit log entries. */
public record AuditLogPage(
        List<AuditLog> content,
        int page,
        int size,
        long totalElements,
        int totalPages) {
}
