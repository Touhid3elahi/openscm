package com.openscm.edi;

import java.time.LocalDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

/**
 * Generates the outbound 997 for an inbound 856/810 once it reached its final state, and stores it as an OUT/997
 * message linked through {@code related_message_id}. Runs inside the caller's (listener's) transaction and never
 * throws for expected cases, so the event publication completes: an unknown message, an envelope that cannot be
 * read (no ISA13/GS06/ST02 to acknowledge) or an already existing 997 is skipped with a log line. Exactly one 997
 * per inbound message: an existing one is skipped, and the unique {@code uk_edi_message_related} constraint turns a
 * concurrent second insert into a DuplicateKeyException that is swallowed here.
 */
@Component
class EdiAcknowledgmentService {

    private static final Logger log = LoggerFactory.getLogger(EdiAcknowledgmentService.class);

    private final EdiMessageMapper mapper;
    private final X12AcknowledgmentWriter writer = new X12AcknowledgmentWriter();
    private final String senderId;
    private final String defaultReceiverId;

    EdiAcknowledgmentService(
            EdiMessageMapper mapper,
            @Value("${openscm.edi.sender-id:OPENSCM}") String senderId,
            @Value("${openscm.edi.receiver-id:SUPPLIER}") String defaultReceiverId) {
        this.mapper = mapper;
        this.senderId = senderId;
        this.defaultReceiverId = defaultReceiverId;
    }

    /** Returns true when a new 997 was stored. */
    boolean acknowledge(long messageId, X12AcknowledgmentWriter.Code code) {
        if (mapper.countAcknowledgments(messageId) > 0) {
            log.info("997 for EDI message {} already exists; skipping", messageId);
            return false;
        }
        EdiMessage inbound = mapper.findById(messageId).orElse(null);
        if (inbound == null || inbound.direction() != EdiDirection.IN) {
            log.info("No inbound EDI message {} to acknowledge; skipping 997", messageId);
            return false;
        }
        X12Envelope.Parsed envelope = X12Envelope.parse(inbound.payload(), functionalCode(inbound.transactionSet()),
                inbound.transactionSet());
        if (!envelope.bodyReadable() || envelope.interchangeControl() == null) {
            log.info("EDI message {} has an unreadable envelope; no 997 is sent", messageId);
            return false;
        }
        List<String[]> segments = envelope.segments();
        String[] isa = segments.get(0);
        String[] gs = segments.get(1);
        String[] st = segments.get(envelope.st());
        String groupControl = X12Envelope.el(gs, 6);
        String transactionControl = X12Envelope.el(st, 2);
        if (groupControl.isEmpty() || transactionControl.isEmpty()) {
            log.info("EDI message {} has no GS06/ST02 control number; no 997 is sent", messageId);
            return false;
        }
        String partner = X12Envelope.el(isa, 6);

        long control = mapper.nextControlNumber();
        String payload = writer.write(
                new X12PurchaseOrderWriter.Interchange(senderId, partner.isEmpty() ? defaultReceiverId : partner,
                        control, LocalDateTime.now()),
                new X12AcknowledgmentWriter.Acknowledged(X12Envelope.el(gs, 1), groupControl, X12Envelope.el(st, 1),
                        transactionControl, code));
        try {
            mapper.insertAcknowledgment(mapper.nextMessageId(), inbound.poNo(),
                    X12PurchaseOrderWriter.controlNumber(control), payload, messageId);
        } catch (DuplicateKeyException ex) {
            log.info("997 for EDI message {} was stored concurrently; skipping", messageId);
            return false;
        }
        return true;
    }

    private static String functionalCode(String transactionSet) {
        return EdiMessageService.TRANSACTION_SET_810.equals(transactionSet) ? "IN" : "SH";
    }
}
