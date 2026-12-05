package com.openscm.audit;

import java.time.Instant;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openscm.events.InvoiceApprovedForPayment;
import com.openscm.events.InvoiceMatched;
import com.openscm.events.InvoicePutOnHold;
import com.openscm.events.InvoiceRejected;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Entity key is the invoice id: invoice numbers are only unique per supplier. */
@Component
class InvoiceAuditListener {

    private static final String ENTITY_TYPE = "INVOICE";

    private final AuditLogMapper mapper;
    private final ObjectMapper objectMapper;

    InvoiceAuditListener(AuditLogMapper mapper, ObjectMapper objectMapper) {
        this.mapper = mapper;
        this.objectMapper = objectMapper;
    }

    @ApplicationModuleListener
    void on(InvoiceMatched event) {
        record("InvoiceMatched", event.invoiceId(), event.actor(), event.occurredAt(), event);
    }

    @ApplicationModuleListener
    void on(InvoicePutOnHold event) {
        record("InvoicePutOnHold", event.invoiceId(), event.actor(), event.occurredAt(), event);
    }

    @ApplicationModuleListener
    void on(InvoiceApprovedForPayment event) {
        record("InvoiceApprovedForPayment", event.invoiceId(), event.actor(), event.occurredAt(), event);
    }

    @ApplicationModuleListener
    void on(InvoiceRejected event) {
        record("InvoiceRejected", event.invoiceId(), event.actor(), event.occurredAt(), event);
    }

    private void record(String eventType, Long invoiceId, String actor, Instant occurredAt, Object event) {
        try {
            mapper.insert(
                    eventType,
                    ENTITY_TYPE,
                    invoiceId,
                    String.valueOf(invoiceId),
                    actor,
                    occurredAt,
                    objectMapper.writeValueAsString(event));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize audit event " + eventType, ex);
        }
    }
}
