package com.openscm.edi;

import java.time.Instant;
import java.util.List;

import com.openscm.events.AsnProcessingFailed;
import com.openscm.events.AsnReceived;
import com.openscm.identity.CurrentUserProvider;
import com.openscm.purchasing.PurchaseOrderQuery;
import com.openscm.purchasing.PurchaseOrderSnapshot;
import com.openscm.purchasing.PurchaseOrderStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Accepts inbound X12 856 files: parses and validates them, stores the interchange as an IN message
 * (RECEIVED, or FAILED with the reason) and publishes {@link AsnReceived}. Rejections are returned as a result
 * (not thrown) so the FAILED row and its audit event are committed.
 */
@Service
@Transactional
class EdiInboundService {

    private static final int ID_COLUMN_LENGTH = 30;
    /** Event payloads must stay small (event_publication.serialized_event is 4000 chars). */
    private static final int REASON_MAX_LENGTH = 500;

    enum Outcome {
        ACCEPTED,
        /** Malformed file or unknown purchase order: 422. */
        REJECTED,
        /** Purchase order in the wrong state, or duplicate shipment: 409. */
        CONFLICT
    }

    record Result(long messageId, Outcome outcome, String poNo, String shipmentId, int lineCount, List<String> errors) {
    }

    private final EdiMessageMapper mapper;
    private final PurchaseOrderQuery purchaseOrders;
    private final CurrentUserProvider currentUserProvider;
    private final ApplicationEventPublisher eventPublisher;
    private final X12AsnReader reader = new X12AsnReader();

    EdiInboundService(
            EdiMessageMapper mapper,
            PurchaseOrderQuery purchaseOrders,
            CurrentUserProvider currentUserProvider,
            ApplicationEventPublisher eventPublisher) {
        this.mapper = mapper;
        this.purchaseOrders = purchaseOrders;
        this.currentUserProvider = currentUserProvider;
        this.eventPublisher = eventPublisher;
    }

    Result receive856(String payload) {
        X12AsnReader.Result parsed = reader.read(payload);
        X12AsnReader.Asn asn = parsed.asn();
        if (!parsed.ok()) {
            return fail(payload, asn, Outcome.REJECTED, parsed.errors());
        }

        // Row lock on the PO serializes this check against concurrent identical uploads and receipts.
        PurchaseOrderSnapshot po = purchaseOrders.lockForReceipt(asn.poNo()).orElse(null);
        if (po == null) {
            return fail(payload, asn, Outcome.REJECTED, List.of("Unknown purchase order: " + asn.poNo()));
        }
        if (po.status() != PurchaseOrderStatus.APPROVED && po.status() != PurchaseOrderStatus.PARTIALLY_RECEIVED) {
            return fail(payload, asn, Outcome.CONFLICT, List.of("Purchase order " + asn.poNo() + " is "
                    + po.status() + "; an ASN can only be accepted for APPROVED or PARTIALLY_RECEIVED orders"));
        }
        if (mapper.countAcceptedAsn(asn.poNo(), asn.shipmentId()) > 0) {
            return fail(payload, asn, Outcome.CONFLICT, List.of("Duplicate ASN: shipment " + asn.shipmentId()
                    + " was already received for purchase order " + asn.poNo()));
        }

        long id = store(payload, asn, EdiStatus.RECEIVED, null);
        String actor = currentUserProvider.currentUser();
        eventPublisher.publishEvent(new AsnReceived(
                id,
                asn.poNo(),
                asn.shipmentId(),
                asn.shipDate(),
                actor,
                Instant.now(),
                asn.lines().stream()
                        .map(l -> new AsnReceived.Line(l.poLineNo(), l.itemCode(), l.shippedQty()))
                        .toList()));
        return new Result(id, Outcome.ACCEPTED, asn.poNo(), asn.shipmentId(), asn.lines().size(), List.of());
    }

    private Result fail(String payload, X12AsnReader.Asn asn, Outcome outcome, List<String> errors) {
        long id = store(payload, asn, EdiStatus.FAILED, String.join("\n", errors));
        eventPublisher.publishEvent(new AsnProcessingFailed(
                id,
                truncate(asn.poNo()),
                truncate(asn.shipmentId()),
                truncate(String.join("; ", errors), REASON_MAX_LENGTH),
                currentUserProvider.currentUser(),
                Instant.now()));
        return new Result(id, outcome, asn.poNo(), asn.shipmentId(), asn.lines().size(), errors);
    }

    private long store(String payload, X12AsnReader.Asn asn, EdiStatus status, String errorText) {
        long id = mapper.nextMessageId();
        mapper.insert(
                id,
                EdiDirection.IN,
                X12AsnReader.TRANSACTION_SET,
                truncate(asn.poNo()),
                asn.interchangeControl(),
                status,
                payload,
                truncate(asn.shipmentId()),
                errorText);
        return id;
    }

    private static String truncate(String value) {
        return truncate(value, ID_COLUMN_LENGTH);
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() > max ? value.substring(0, max) : value;
    }
}
