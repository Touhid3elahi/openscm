package com.openscm.edi;

import com.openscm.events.AsnProcessed;
import com.openscm.events.AsnProcessingFailed;
import com.openscm.events.EdiInvoiceFailed;
import com.openscm.events.EdiInvoiceProcessed;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Moves an inbound message out of RECEIVED once receiving (856) or invoice (810) reports the outcome. Both updates are guarded in
 * SQL (WHERE status = 'RECEIVED'), so replays and edi's own already-FAILED rejections are no-ops. In the same transaction the
 * outbound 997 is generated for the final state (AK5 A, E for an ASN with exception lines, R for a rejected file); it is
 * idempotent, so replays never create a second 997.
 */
@Component
class EdiInboundListener {

    private final EdiMessageMapper mapper;
    private final EdiAcknowledgmentService acknowledgments;

    EdiInboundListener(EdiMessageMapper mapper, EdiAcknowledgmentService acknowledgments) {
        this.mapper = mapper;
        this.acknowledgments = acknowledgments;
    }

    @ApplicationModuleListener
    void on(AsnProcessed event) {
        mapper.markProcessed(event.messageId());
        acknowledgments.acknowledge(event.messageId(),
                event.exceptionLineCount() > 0 ? X12AcknowledgmentWriter.Code.E : X12AcknowledgmentWriter.Code.A);
    }

    @ApplicationModuleListener
    void on(AsnProcessingFailed event) {
        mapper.markFailed(event.messageId(), event.reason());
        acknowledgments.acknowledge(event.messageId(), X12AcknowledgmentWriter.Code.R);
    }

    @ApplicationModuleListener
    void on(EdiInvoiceProcessed event) {
        mapper.markInvoiceProcessed(event.messageId(), event.invoiceId());
        acknowledgments.acknowledge(event.messageId(), X12AcknowledgmentWriter.Code.A);
    }

    @ApplicationModuleListener
    void on(EdiInvoiceFailed event) {
        mapper.markFailed(event.messageId(), event.reason());
        acknowledgments.acknowledge(event.messageId(), X12AcknowledgmentWriter.Code.R);
    }
}
