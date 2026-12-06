package com.openscm.edi;

import com.openscm.events.AsnProcessed;
import com.openscm.events.AsnProcessingFailed;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Moves an inbound message out of RECEIVED once receiving reports the outcome. Both updates are guarded in
 * SQL (WHERE status = 'RECEIVED'), so replays and edi's own already-FAILED rejections are no-ops.
 */
@Component
class EdiInboundListener {

    private final EdiMessageMapper mapper;

    EdiInboundListener(EdiMessageMapper mapper) {
        this.mapper = mapper;
    }

    @ApplicationModuleListener
    void on(AsnProcessed event) {
        mapper.markProcessed(event.messageId());
    }

    @ApplicationModuleListener
    void on(AsnProcessingFailed event) {
        mapper.markFailed(event.messageId(), event.reason());
    }
}
