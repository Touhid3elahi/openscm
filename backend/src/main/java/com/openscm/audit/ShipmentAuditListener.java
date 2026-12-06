package com.openscm.audit;

import java.time.Instant;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openscm.events.LabelReissued;
import com.openscm.events.ShipmentCancelled;
import com.openscm.events.ShipmentConfirmed;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Entity type SHIPMENT, entity id = shipment id, entity key = shipment no (label reissues included). */
@Component
class ShipmentAuditListener {

    private static final String ENTITY_TYPE = "SHIPMENT";

    private final AuditLogMapper mapper;
    private final ObjectMapper objectMapper;

    ShipmentAuditListener(AuditLogMapper mapper, ObjectMapper objectMapper) {
        this.mapper = mapper;
        this.objectMapper = objectMapper;
    }

    @ApplicationModuleListener
    void on(ShipmentConfirmed event) {
        record("ShipmentConfirmed", event.shipmentId(), event.shipmentNo(), event.actor(), event.occurredAt(), event);
    }

    @ApplicationModuleListener
    void on(ShipmentCancelled event) {
        record("ShipmentCancelled", event.shipmentId(), event.shipmentNo(), event.actor(), event.occurredAt(), event);
    }

    @ApplicationModuleListener
    void on(LabelReissued event) {
        record("LabelReissued", event.shipmentId(), event.shipmentNo(), event.actor(), event.occurredAt(), event);
    }

    private void record(String eventType, Long shipmentId, String shipmentNo, String actor, Instant occurredAt,
            Object event) {
        try {
            mapper.insert(eventType, ENTITY_TYPE, shipmentId, shipmentNo, actor, occurredAt,
                    objectMapper.writeValueAsString(event));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize audit event " + eventType, ex);
        }
    }
}
