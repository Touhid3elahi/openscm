package com.openscm.receiving;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.openscm.events.GoodsReceiptPosted;
import com.openscm.identity.CurrentUserProvider;
import com.openscm.purchasing.PurchaseOrderQuery;
import com.openscm.purchasing.PurchaseOrderSnapshot;
import com.openscm.purchasing.PurchaseOrderStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class GoodsReceiptService {

    private static final String EXPECTED_RECEIPT_STATE = "EXPECTED_RECEIPT_STATE";
    private static final DateTimeFormatter GR_DATE = DateTimeFormatter.BASIC_ISO_DATE;

    private final GoodsReceiptMapper mapper;
    private final ExpectedReceiptMapper expectedReceipts;
    private final PurchaseOrderQuery purchaseOrders;
    private final CurrentUserProvider currentUserProvider;
    private final ApplicationEventPublisher eventPublisher;

    GoodsReceiptService(
            GoodsReceiptMapper mapper,
            ExpectedReceiptMapper expectedReceipts,
            PurchaseOrderQuery purchaseOrders,
            CurrentUserProvider currentUserProvider,
            ApplicationEventPublisher eventPublisher) {
        this.mapper = mapper;
        this.expectedReceipts = expectedReceipts;
        this.purchaseOrders = purchaseOrders;
        this.currentUserProvider = currentUserProvider;
        this.eventPublisher = eventPublisher;
    }

    record LineInput(int poLineNo, BigDecimal receivedQty) {
    }

    record PostInput(
            String poNo, LocalDate receivedDate, String remarks, List<LineInput> lines, Long expectedReceiptId) {

        PostInput(String poNo, LocalDate receivedDate, String remarks, List<LineInput> lines) {
            this(poNo, receivedDate, remarks, lines, null);
        }
    }

    GoodsReceiptDetail post(PostInput input) {
        String poNo = input.poNo().trim();
        PurchaseOrderSnapshot po = purchaseOrders.lockForReceipt(poNo).orElseThrow(() ->
                new GoodsReceiptValidationException(
                        "Goods receipt validation failed", Map.of("poNo", "Unknown purchase order: " + poNo)));

        Map<Integer, PurchaseOrderSnapshot.Line> poLines = new HashMap<>();
        po.lines().forEach(l -> poLines.put(l.lineNo(), l));
        validateLines(input.lines(), poLines);

        if (po.status() != PurchaseOrderStatus.APPROVED && po.status() != PurchaseOrderStatus.PARTIALLY_RECEIVED) {
            throw new InvalidReceiptStateException(
                    "Goods can only be received against APPROVED or PARTIALLY_RECEIVED purchase orders", poNo);
        }

        if (input.expectedReceiptId() != null) {
            checkExpectedReceipt(input.expectedReceiptId(), poNo);
        }

        Map<Integer, BigDecimal> alreadyReceived = receivedByLine(poNo);
        List<OverReceiptException.LineViolation> violations = new ArrayList<>();
        for (LineInput line : input.lines()) {
            PurchaseOrderSnapshot.Line poLine = poLines.get(line.poLineNo());
            BigDecimal received = alreadyReceived.getOrDefault(line.poLineNo(), BigDecimal.ZERO);
            BigDecimal remaining = poLine.orderedQty().subtract(received);
            if (line.receivedQty().compareTo(remaining) > 0) {
                violations.add(new OverReceiptException.LineViolation(
                        line.poLineNo(),
                        poLine.itemCode(),
                        poLine.orderedQty(),
                        received,
                        line.receivedQty(),
                        remaining.max(BigDecimal.ZERO)));
            }
        }
        if (!violations.isEmpty()) {
            throw new OverReceiptException(poNo, violations);
        }

        String actor = currentUserProvider.currentUser();
        long id = mapper.nextReceiptId();
        String grNo = String.format("GR-%s-%04d", GR_DATE.format(input.receivedDate()), mapper.nextGrNoSeq());
        mapper.insertReceipt(id, grNo, poNo, input.receivedDate(), actor, normalizeRemarks(input.remarks()));

        if (input.expectedReceiptId() != null
                && expectedReceipts.confirm(input.expectedReceiptId(), grNo, actor) == 0) {
            throw new InvalidReceiptStateException(
                    "Expected receipt " + input.expectedReceiptId() + " is already confirmed", EXPECTED_RECEIPT_STATE);
        }

        Map<Integer, BigDecimal> cumulative = new HashMap<>(alreadyReceived);
        List<GoodsReceiptPosted.Line> eventLines = new ArrayList<>();
        for (LineInput line : input.lines()) {
            PurchaseOrderSnapshot.Line poLine = poLines.get(line.poLineNo());
            mapper.insertLine(id, line.poLineNo(), poLine.itemCode(), line.receivedQty());
            cumulative.merge(line.poLineNo(), line.receivedQty(), BigDecimal::add);
            eventLines.add(new GoodsReceiptPosted.Line(line.poLineNo(), poLine.itemCode(), line.receivedQty()));
        }

        boolean fullyReceived = po.lines().stream().allMatch(l ->
                cumulative.getOrDefault(l.lineNo(), BigDecimal.ZERO).compareTo(l.orderedQty()) >= 0);

        eventPublisher.publishEvent(
                new GoodsReceiptPosted(id, grNo, poNo, actor, Instant.now(), fullyReceived, eventLines));
        return get(grNo).orElseThrow();
    }

    /** The PO row is already locked by the caller, so the status cannot change concurrently with a receipt. */
    private void checkExpectedReceipt(long expectedReceiptId, String poNo) {
        ExpectedReceipt expected = expectedReceipts.findById(expectedReceiptId).orElseThrow(() ->
                new GoodsReceiptValidationException("Goods receipt validation failed",
                        Map.of("expectedReceiptId", "Unknown expected receipt: " + expectedReceiptId)));
        if (!expected.poNo().equals(poNo)) {
            throw new GoodsReceiptValidationException("Goods receipt validation failed",
                    Map.of("expectedReceiptId", "Expected receipt belongs to purchase order " + expected.poNo()));
        }
        if (!"EXPECTED".equals(expected.status())) {
            throw new InvalidReceiptStateException(
                    "Expected receipt " + expectedReceiptId + " is already " + expected.status().toLowerCase(),
                    EXPECTED_RECEIPT_STATE);
        }
    }

    @Transactional(readOnly = true)
    Optional<GoodsReceiptDetail> get(String grNo) {
        return mapper.findByGrNo(grNo)
                .map(header -> GoodsReceiptDetail.of(header, mapper.findLinesByGrId(header.id())));
    }

    @Transactional(readOnly = true)
    GoodsReceiptPage list(String poNo, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String normalizedPoNo = poNo == null || poNo.isBlank() ? null : poNo.trim();

        long totalElements = mapper.countAll(normalizedPoNo);
        int totalPages = (int) Math.ceil((double) totalElements / safeSize);
        List<GoodsReceipt> content = totalElements == 0
                ? List.of()
                : mapper.findAll(normalizedPoNo, safeSize, safePage * safeSize);
        return new GoodsReceiptPage(content, safePage, safeSize, totalElements, totalPages);
    }

    @Transactional(readOnly = true)
    Optional<ReceiptProgress> progress(String poNo) {
        return purchaseOrders.findByPoNo(poNo).map(po -> {
            Map<Integer, BigDecimal> received = receivedByLine(po.poNo());
            List<ReceiptProgress.Line> lines = po.lines().stream()
                    .map(l -> {
                        BigDecimal qty = received.getOrDefault(l.lineNo(), BigDecimal.ZERO);
                        return new ReceiptProgress.Line(
                                l.lineNo(),
                                l.itemCode(),
                                l.orderedQty(),
                                qty,
                                l.orderedQty().subtract(qty).max(BigDecimal.ZERO));
                    })
                    .toList();
            return new ReceiptProgress(po.poNo(), po.status(), lines);
        });
    }

    private Map<Integer, BigDecimal> receivedByLine(String poNo) {
        Map<Integer, BigDecimal> received = new HashMap<>();
        for (ReceivedQuantity q : mapper.sumReceivedByPoNo(poNo)) {
            received.put(q.poLineNo(), q.receivedQty());
        }
        return received;
    }

    private static void validateLines(List<LineInput> lines, Map<Integer, PurchaseOrderSnapshot.Line> poLines) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        Set<Integer> seen = new HashSet<>();
        for (int i = 0; i < lines.size(); i++) {
            int lineNo = lines.get(i).poLineNo();
            if (!poLines.containsKey(lineNo)) {
                fieldErrors.put("lines[" + i + "].poLineNo", "Unknown purchase order line: " + lineNo);
            } else if (!seen.add(lineNo)) {
                fieldErrors.put("lines[" + i + "].poLineNo", "Duplicate purchase order line: " + lineNo);
            }
        }
        if (!fieldErrors.isEmpty()) {
            throw new GoodsReceiptValidationException("Goods receipt validation failed", fieldErrors);
        }
    }

    private static String normalizeRemarks(String remarks) {
        if (remarks == null || remarks.isBlank()) {
            return null;
        }
        return remarks.trim();
    }
}
