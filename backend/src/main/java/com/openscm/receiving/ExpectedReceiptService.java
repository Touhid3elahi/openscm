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
import com.openscm.purchasing.PurchaseOrderQuery;
import com.openscm.purchasing.PurchaseOrderSnapshot;
import com.openscm.purchasing.PurchaseOrderStatus;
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

    static final String STATUS_OK = "OK";
    static final String STATUS_EXCEPTION = "EXCEPTION";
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

    void createFromAsn(AsnReceived event) {
        if (mapper.countByEdiMessageId(event.messageId()) > 0) {
            return; // replayed publication: already processed
        }
        // Same row lock as goods receipts, so quantities cannot change between the check and the insert.
        PurchaseOrderSnapshot po = purchaseOrders.lockForReceipt(event.poNo()).orElse(null);
        if (po == null) {
            fail(event, "Unknown purchase order: " + event.poNo());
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
        mapper.insert(id, event.poNo(), event.shipmentId(), event.shipDate(), event.messageId());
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
