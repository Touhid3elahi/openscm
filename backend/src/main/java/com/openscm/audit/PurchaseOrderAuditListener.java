package com.openscm.audit;

import java.time.Instant;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openscm.purchasing.PurchaseOrderApproved;
import com.openscm.purchasing.PurchaseOrderCreated;
import com.openscm.purchasing.PurchaseOrderReceiptStatusChanged;
import com.openscm.purchasing.PurchaseOrderRejected;
import com.openscm.purchasing.PurchaseOrderReopened;
import com.openscm.purchasing.PurchaseOrderSubmitted;
import com.openscm.purchasing.PurchaseOrderUpdated;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
class PurchaseOrderAuditListener {

    private static final String ENTITY_TYPE = "PURCHASE_ORDER";

    private final AuditLogMapper mapper;
    private final ObjectMapper objectMapper;

    PurchaseOrderAuditListener(AuditLogMapper mapper, ObjectMapper objectMapper) {
        this.mapper = mapper;
        this.objectMapper = objectMapper;
    }

    @ApplicationModuleListener
    void on(PurchaseOrderCreated event) {
        record("PurchaseOrderCreated", event.poId(), event.poNo(), event.actor(), event.occurredAt(), event);
    }

    @ApplicationModuleListener
    void on(PurchaseOrderUpdated event) {
        record("PurchaseOrderUpdated", event.poId(), event.poNo(), event.actor(), event.occurredAt(), event);
    }

    @ApplicationModuleListener
    void on(PurchaseOrderSubmitted event) {
        record("PurchaseOrderSubmitted", event.poId(), event.poNo(), event.actor(), event.occurredAt(), event);
    }

    @ApplicationModuleListener
    void on(PurchaseOrderApproved event) {
        record("PurchaseOrderApproved", event.poId(), event.poNo(), event.actor(), event.occurredAt(), event);
    }

    @ApplicationModuleListener
    void on(PurchaseOrderRejected event) {
        record("PurchaseOrderRejected", event.poId(), event.poNo(), event.actor(), event.occurredAt(), event);
    }

    @ApplicationModuleListener
    void on(PurchaseOrderReopened event) {
        record("PurchaseOrderReopened", event.poId(), event.poNo(), event.actor(), event.occurredAt(), event);
    }

    @ApplicationModuleListener
    void on(PurchaseOrderReceiptStatusChanged event) {
        record("PurchaseOrderReceiptStatusChanged", event.poId(), event.poNo(), event.actor(), event.occurredAt(), event);
    }

    private void record(
            String eventType,
            long entityId,
            String entityKey,
            String actor,
            Instant occurredAt,
            Object event) {
        try {
            String payload = objectMapper.writeValueAsString(event);
            mapper.insert(eventType, ENTITY_TYPE, entityId, entityKey, actor, occurredAt, payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize audit event " + eventType, ex);
        }
    }
}
