package com.openscm.audit;

import java.time.Instant;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openscm.events.EdiInvoiceFailed;
import com.openscm.events.EdiInvoiceProcessed;
import com.openscm.events.InvoiceReceivedViaEdi;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Inbound 810 lifecycle; entity key is the EDI message id (the invoice itself is audited as INVOICE). */
@Component
class EdiInvoiceAuditListener {

    private static final String ENTITY_TYPE = "EDI_MESSAGE";

    private final AuditLogMapper mapper;
    private final ObjectMapper objectMapper;

    EdiInvoiceAuditListener(AuditLogMapper mapper, ObjectMapper objectMapper) {
        this.mapper = mapper;
        this.objectMapper = objectMapper;
    }

    @ApplicationModuleListener
    void on(InvoiceReceivedViaEdi event) {
        record("InvoiceReceivedViaEdi", event.messageId(), event.actor(), event.occurredAt(), event);
    }

    @ApplicationModuleListener
    void on(EdiInvoiceProcessed event) {
        record("EdiInvoiceProcessed", event.messageId(), event.actor(), event.occurredAt(), event);
    }

    @ApplicationModuleListener
    void on(EdiInvoiceFailed event) {
        record("EdiInvoiceFailed", event.messageId(), event.actor(), event.occurredAt(), event);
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
