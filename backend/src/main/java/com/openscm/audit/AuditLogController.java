package com.openscm.audit;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/audit/logs")
class AuditLogController {

    private final AuditLogMapper mapper;

    AuditLogController(AuditLogMapper mapper) {
        this.mapper = mapper;
    }

    @GetMapping
    AuditLogPage list(
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) String entityKey,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String normType = entityType == null || entityType.isBlank() ? null : entityType.trim();
        String normKey = entityKey == null || entityKey.isBlank() ? null : entityKey.trim();

        long totalElements = mapper.countAll(normType, normKey);
        int totalPages = (int) Math.ceil((double) totalElements / safeSize);
        List<AuditLog> content = totalElements == 0
                ? List.of()
                : mapper.findAll(normType, normKey, safeSize, safePage * safeSize);
        return new AuditLogPage(content, safePage, safeSize, totalElements, totalPages);
    }
}
