package com.openscm.audit;

import java.time.Instant;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** Append-only audit log mapper (no update or delete). SQL in resources/mapper/audit/AuditLogMapper.xml */
@Mapper
interface AuditLogMapper {

    void insert(
            @Param("eventType") String eventType,
            @Param("entityType") String entityType,
            @Param("entityId") long entityId,
            @Param("entityKey") String entityKey,
            @Param("actor") String actor,
            @Param("occurredAt") Instant occurredAt,
            @Param("payload") String payload);

    List<AuditLog> findAll(
            @Param("entityType") String entityType,
            @Param("entityKey") String entityKey,
            @Param("limit") int limit,
            @Param("offset") int offset);

    long countAll(
            @Param("entityType") String entityType,
            @Param("entityKey") String entityKey);
}
