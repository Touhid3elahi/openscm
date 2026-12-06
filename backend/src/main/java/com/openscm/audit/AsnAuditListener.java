package com.openscm.audit;

import java.time.Instant;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openscm.events.AsnProcessed;
import com.openscm.events.AsnProcessingFailed;
import com.openscm.events.AsnReceived;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Entity key is the EDI message id: the same shipment id can be sent for different purchase orders. */
@Component
class AsnAuditListener {

    private static final String ENTITY_TYPE = "EDI_MESSAGE";

    private final AuditLogMapper mapper;
    private final ObjectMapper objectMapper;

    AsnAuditListener(AuditLogMapper mapper, ObjectMapper objectMapper) {
        this.mapper = mapper;
        this.objectMapper = objectMapper;
    }

    @ApplicationModuleListener
    void on(AsnReceived event) {
        record("AsnReceived", event.messageId(), event.actor(), event.occurredAt(), event);
    }

    @ApplicationModuleListener
    void on(AsnProcessed event) {
        record("AsnProcessed", event.messageId(), event.actor(), event.occurredAt(), event);
    }

    @ApplicationModuleListener
    void on(AsnProcessingFailed event) {
        record("AsnProcessingFailed", event.messageId(), event.actor(), event.occurredAt(), event);
    }

    private void record(String eventType, Long messageId, String actor, Instant occurredAt, Object event) {
        try {
            mapper.insert(
                    eventType,
                    ENTITY_TYPE,
                    messageId,
                    String.valueOf(messageId),
                    actor,
                    occurredAt,
                    objectMapper.writeValueAsString(event));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize audit event " + eventType, ex);
        }
    }
}
