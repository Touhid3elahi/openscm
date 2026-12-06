package com.openscm.receiving;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.openscm.events.AsnProcessed;
import com.openscm.events.AsnProcessingFailed;
import com.openscm.events.AsnReceived;
import com.openscm.events.ShipmentCancelled;
import com.openscm.events.ShipmentConfirmed;
import com.openscm.purchasing.PurchaseOrderQuery;
import com.openscm.purchasing.PurchaseOrderSnapshot;
import com.openscm.purchasing.PurchaseOrderStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Turns an {@link AsnReceived} into an expected receipt that pre-fills the goods receipt form. Lines that
 * cannot be accepted (unknown line, item mismatch, more than the remaining quantity) become EXCEPTION lines;
 * they never fail the whole file.
 */
@Service
@Transactional
class ExpectedReceiptService {

    private static final Logger log = LoggerFactory.getLogger(ExpectedReceiptService.class);

    static final String STATUS_OK = "OK";
    static final String STATUS_EXCEPTION = "EXCEPTION";
    static final String SOURCE_EDI = "EDI";
    static final String SOURCE_PORTAL = "PORTAL";
    private static final String EXPECTED = "EXPECTED";
    private static final String CANCELLED = "CANCELLED";
    private static final int MAX_LIST = 50;

    private final ExpectedReceiptMapper mapper;
    private final GoodsReceiptMapper receiptMapper;
    private final PurchaseOrderQuery purchaseOrders;
    private final ApplicationEventPublisher eventPublisher;

    ExpectedReceiptService(
            ExpectedReceiptMapper mapper,
            GoodsReceiptMapper receiptMapper,
            PurchaseOrderQuery purchaseOrders,
            ApplicationEventPublisher eventPublisher) {
        this.mapper = mapper;
        this.receiptMapper = receiptMapper;
        this.purchaseOrders = purchaseOrders;
        this.eventPublisher = eventPublisher;
    }

    /**
     * Idempotent: a republished publication (e.g. after a restart between commit and completion) or a second
     * delivery of the same event finds the existing expected receipt and returns without error, so the
     * publication completes instead of failing on the unique constraints forever.
     */
    void createFromAsn(AsnReceived event) {
        // Same row lock as goods receipts, so quantities cannot change between the check and the insert, and
        // concurrent deliveries of the same event are serialized before the existence check.
        PurchaseOrderSnapshot po = purchaseOrders.lockForReceipt(event.poNo()).orElse(null);
        if (po == null) {
            fail(event, "Unknown purchase order: " + event.poNo());
            return;
        }
        // Checked before the status: a replay after the goods were received must not report a failure.
        if (mapper.countExisting(event.messageId(), event.poNo(), event.shipmentId()) > 0) {
            log.info("Expected receipt already exists for EDI message {} (PO {}, shipment {}); skipping replayed ASN",
                    event.messageId(), event.poNo(), event.shipmentId());
            return;
        }
        if (po.status() != PurchaseOrderStatus.APPROVED && po.status() != PurchaseOrderStatus.PARTIALLY_RECEIVED) {
            fail(event, "Purchase order " + event.poNo() + " is " + po.status() + " and cannot receive goods");
            return;
        }

        Map<Integer, BigDecimal> claimed = new HashMap<>();
        for (ReceivedQuantity q : receiptMapper.sumReceivedByPoNo(event.poNo())) {
            claimed.merge(q.poLineNo(), q.receivedQty(), BigDecimal::add);
        }
        for (ReceivedQuantity q : mapper.sumOpenExpectedByPoNo(event.poNo())) {
            claimed.merge(q.poLineNo(), q.receivedQty(), BigDecimal::add);
        }

        long id = mapper.nextId();
        mapper.insert(id, event.poNo(), event.shipmentId(), event.shipDate(), event.messageId(), SOURCE_EDI, EXPECTED);
        int exceptions = 0;
        int asnLineNo = 0;
        for (AsnReceived.Line line : event.lines()) {
            asnLineNo++;
            Resolution r = resolve(po, line, claimed);
            if (r.exceptionCode != null) {
                exceptions++;
            }
            mapper.insertLine(id, asnLineNo, r.poLineNo, r.itemCode, line.shippedQty(),
                    r.exceptionCode == null ? STATUS_OK : STATUS_EXCEPTION, r.exceptionCode, r.exceptionDetail);
        }
        eventPublisher.publishEvent(new AsnProcessed(
                event.messageId(), id, event.poNo(), event.shipmentId(), exceptions, event.actor(), Instant.now()));
    }

    /**
     * Creates the PORTAL expected receipt for a confirmed shipment: the same header/lines (and the same per-line
     * checks) as for an inbound EDI 856, with {@code shipment_id} = shipment no and no EDI message. Idempotent: under
     * the PO row lock an existing row for the PO + shipment no (re-delivered event, or the CANCELLED placeholder of a
     * cancellation that was processed first) is skipped with an INFO log, so the publication completes.
     */
    void createFromShipment(ShipmentConfirmed event) {
        PurchaseOrderSnapshot po = purchaseOrders.lockForReceipt(event.poNo()).orElse(null);
        if (po == null) {
            log.warn("Shipment {} refers to unknown purchase order {}; no expected receipt created",
                    event.shipmentNo(), event.poNo());
            return;
        }
        if (mapper.countByShipment(event.poNo(), event.shipmentNo()) > 0) {
            log.info("Expected receipt already exists for shipment {} (PO {}); skipping replayed event",
                    event.shipmentNo(), event.poNo());
            return;
        }
        if (po.status() != PurchaseOrderStatus.APPROVED && po.status() != PurchaseOrderStatus.PARTIALLY_RECEIVED) {
            log.warn("Purchase order {} is {}; no expected receipt created for shipment {}",
                    event.poNo(), po.status(), event.shipmentNo());
            return;
        }

        Map<Integer, BigDecimal> claimed = new HashMap<>();
        for (ReceivedQuantity q : receiptMapper.sumReceivedByPoNo(event.poNo())) {
            claimed.merge(q.poLineNo(), q.receivedQty(), BigDecimal::add);
        }
        for (ReceivedQuantity q : mapper.sumOpenExpectedByPoNo(event.poNo())) {
            claimed.merge(q.poLineNo(), q.receivedQty(), BigDecimal::add);
        }

        long id = mapper.nextId();
        mapper.insert(id, event.poNo(), event.shipmentNo(), event.shipDate(), null, SOURCE_PORTAL, EXPECTED);
        int lineNo = 0;
        for (ShipmentConfirmed.Line line : event.lines()) {
            lineNo++;
            Resolution r = resolve(po, new AsnReceived.Line(line.poLineNo(), line.itemCode(), line.shippedQty()), claimed);
            mapper.insertLine(id, lineNo, r.poLineNo, r.itemCode, line.shippedQty(),
                    r.exceptionCode == null ? STATUS_OK : STATUS_EXCEPTION, r.exceptionCode, r.exceptionDetail);
        }
    }

    /**
     * Cancels the PORTAL expected receipt of a cancelled shipment. When the confirmation has not been processed yet
     * (both listeners are asynchronous), a CANCELLED placeholder without lines is inserted so the late
     * {@link #createFromShipment} skips it. Idempotent.
     */
    void cancelFromShipment(ShipmentCancelled event) {
        if (!event.wasConfirmed()) {
            return;
        }
        if (purchaseOrders.lockForReceipt(event.poNo()).isEmpty()) {
            return;
        }
        if (mapper.cancelPortal(event.poNo(), event.shipmentNo()) > 0) {
            return;
        }
        if (mapper.countByShipment(event.poNo(), event.shipmentNo()) == 0) {
            mapper.insert(mapper.nextId(), event.poNo(), event.shipmentNo(), null, null, SOURCE_PORTAL, CANCELLED);
        } else {
            log.info("Expected receipt for shipment {} (PO {}) is not EXPECTED; nothing to cancel",
                    event.shipmentNo(), event.poNo());
        }
    }

    private record Resolution(Integer poLineNo, String itemCode, String exceptionCode, String exceptionDetail) {
    }

    private static Resolution resolve(PurchaseOrderSnapshot po, AsnReceived.Line line, Map<Integer, BigDecimal> claimed) {
        PurchaseOrderSnapshot.Line poLine;
        if (line.poLineNo() != null) {
            poLine = po.lines().stream().filter(l -> l.lineNo() == line.poLineNo()).findFirst().orElse(null);
            if (poLine == null) {
                return new Resolution(line.poLineNo(), line.itemCode(), "UNKNOWN_LINE",
                        "PO line " + line.poLineNo() + " does not exist on " + po.poNo());
            }
            if (line.itemCode() != null && !line.itemCode().equals(poLine.itemCode())) {
                return new Resolution(line.poLineNo(), line.itemCode(), "ITEM_MISMATCH",
                        "PO line " + line.poLineNo() + " is item " + poLine.itemCode() + ", not " + line.itemCode());
            }
        } else {
            List<PurchaseOrderSnapshot.Line> candidates = po.lines().stream()
                    .filter(l -> l.itemCode().equals(line.itemCode())).toList();
            if (candidates.isEmpty()) {
                return new Resolution(null, line.itemCode(), "UNKNOWN_LINE",
                        "Item " + line.itemCode() + " is not on " + po.poNo());
            }
            if (candidates.size() > 1) {
                return new Resolution(null, line.itemCode(), "AMBIGUOUS_ITEM",
                        "Item " + line.itemCode() + " is on several PO lines; the ASN must give the PO line number");
            }
            poLine = candidates.get(0);
        }

        BigDecimal taken = claimed.getOrDefault(poLine.lineNo(), BigDecimal.ZERO);
        BigDecimal remaining = poLine.orderedQty().subtract(taken).max(BigDecimal.ZERO);
        if (line.shippedQty().compareTo(remaining) > 0) {
            return new Resolution(poLine.lineNo(), poLine.itemCode(), "QTY_EXCEEDS_REMAINING",
                    "Shipped " + line.shippedQty().stripTrailingZeros().toPlainString() + " but only "
                            + remaining.stripTrailingZeros().toPlainString() + " remaining on line " + poLine.lineNo());
        }
        claimed.merge(poLine.lineNo(), line.shippedQty(), BigDecimal::add);
        return new Resolution(poLine.lineNo(), poLine.itemCode(), null, null);
    }

    private void fail(AsnReceived event, String reason) {
        eventPublisher.publishEvent(new AsnProcessingFailed(
                event.messageId(), event.poNo(), event.shipmentId(), reason, event.actor(), Instant.now()));
    }

    @Transactional(readOnly = true)
    Optional<ExpectedReceiptDetail> get(long id) {
        return mapper.findById(id).map(h -> ExpectedReceiptDetail.of(h, mapper.findLines(h.id())));
    }

    @Transactional(readOnly = true)
    List<ExpectedReceiptDetail> list(String poNo, String status) {
        String po = poNo == null || poNo.isBlank() ? null : poNo.trim();
        String st = status == null || status.isBlank() ? null : status.trim().toUpperCase();
        return mapper.findAll(po, st, MAX_LIST).stream()
                .map(h -> ExpectedReceiptDetail.of(h, mapper.findLines(h.id())))
                .toList();
    }
}
