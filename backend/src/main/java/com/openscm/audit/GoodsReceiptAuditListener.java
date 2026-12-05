package com.openscm.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openscm.events.GoodsReceiptPosted;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
class GoodsReceiptAuditListener {

    private static final String ENTITY_TYPE = "GOODS_RECEIPT";

    private final AuditLogMapper mapper;
    private final ObjectMapper objectMapper;

    GoodsReceiptAuditListener(AuditLogMapper mapper, ObjectMapper objectMapper) {
        this.mapper = mapper;
        this.objectMapper = objectMapper;
    }

    @ApplicationModuleListener
    void on(GoodsReceiptPosted event) {
        try {
            String payload = objectMapper.writeValueAsString(event);
            mapper.insert(
                    "GoodsReceiptPosted",
                    ENTITY_TYPE,
                    event.grId(),
                    event.grNo(),
                    event.actor(),
                    event.occurredAt(),
                    payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize audit event GoodsReceiptPosted", ex);
        }
    }
}
