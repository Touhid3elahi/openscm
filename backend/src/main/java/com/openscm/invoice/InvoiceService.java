package com.openscm.invoice;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openscm.events.EdiInvoiceFailed;
import com.openscm.events.EdiInvoiceProcessed;
import com.openscm.events.InvoiceApprovedForPayment;
import com.openscm.events.InvoiceMatched;
import com.openscm.events.InvoicePutOnHold;
import com.openscm.events.InvoiceReceivedViaEdi;
import com.openscm.events.InvoiceRejected;
import com.openscm.identity.CurrentUserProvider;
import com.openscm.purchasing.PurchaseOrderQuery;
import com.openscm.purchasing.PurchaseOrderSnapshot;
import com.openscm.purchasing.PurchaseOrderStatus;
import com.openscm.receiving.GoodsReceiptQuery;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class InvoiceService {

    private static final Logger log = LoggerFactory.getLogger(InvoiceService.class);
    /** Event payloads must stay small (event_publication.serialized_event is 4000 chars). */
    private static final int REASON_MAX_LENGTH = 500;

    private final InvoiceMapper mapper;
    private final PurchaseOrderQuery purchaseOrders;
    private final GoodsReceiptQuery goodsReceipts;
    private final CurrentUserProvider currentUserProvider;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;
    private final BigDecimal priceTolerance;

    InvoiceService(
            InvoiceMapper mapper,
            PurchaseOrderQuery purchaseOrders,
            GoodsReceiptQuery goodsReceipts,
            CurrentUserProvider currentUserProvider,
            ApplicationEventPublisher eventPublisher,
            ObjectMapper objectMapper,
            @Value("${openscm.invoice.price-tolerance:0.02}") BigDecimal priceTolerance) {
        this.mapper = mapper;
        this.purchaseOrders = purchaseOrders;
        this.goodsReceipts = goodsReceipts;
        this.currentUserProvider = currentUserProvider;
        this.eventPublisher = eventPublisher;
        this.objectMapper = objectMapper;
        this.priceTolerance = priceTolerance;
    }

    record LineInput(int poLineNo, BigDecimal quantity, BigDecimal unitPrice) {
    }

    record CreateInput(
            String invoiceNo,
            String supplierCode,
            String poNo,
            LocalDate invoiceDate,
            String currency,
            List<LineInput> lines) {
    }

    InvoiceDetail create(CreateInput input) {
        String poNo = input.poNo().trim();
        String supplierCode = input.supplierCode().trim();
        String invoiceNo = input.invoiceNo().trim();
        String currency = input.currency().trim().toUpperCase(Locale.ROOT);

        // The PO lock comes first so invoice ids follow the order in which invoices are serialized per PO.
        PurchaseOrderSnapshot po = purchaseOrders.lockForInvoice(poNo).orElseThrow(() ->
                new InvoiceValidationException(
                        "Invoice validation failed", Map.of("poNo", "Unknown purchase order: " + poNo)));
        return createLocked(
                new CreateInput(invoiceNo, supplierCode, poNo, input.invoiceDate(), currency, input.lines()),
                po, currentUserProvider.currentUser(), InvoiceSource.MANUAL, null);
    }

    /**
     * Creates the invoice for an accepted inbound 810 through the same path as {@link #create} (so the normal
     * 3-way match runs) with source EDI. Idempotent: under the PO row lock, a message that already has its invoice
     * (republished or re-delivered event) is skipped with an INFO log. Domain failures (e.g. a manual invoice with
     * the same number created meanwhile) are published as {@link EdiInvoiceFailed} instead of thrown, so the
     * publication completes; they are raised before any write, and the self-invocation of {@code createLocked}
     * keeps the transaction committable.
     */
    void createFromEdi(InvoiceReceivedViaEdi event) {
        String actor = event.actor();
        PurchaseOrderSnapshot po = purchaseOrders.lockForInvoice(event.poNo()).orElse(null);
        if (mapper.countByEdiMessageId(event.messageId()) > 0) {
            log.info("Invoice for EDI message {} already exists; skipping duplicate InvoiceReceivedViaEdi",
                    event.messageId());
            return;
        }
        if (po == null) {
            ediFailed(event, "Unknown purchase order: " + event.poNo());
            return;
        }
        CreateInput input = new CreateInput(
                event.invoiceNo(),
                event.supplierCode(),
                event.poNo(),
                event.invoiceDate(),
                event.currency() != null ? event.currency() : po.currency(),
                event.lines().stream()
                        .map(l -> new LineInput(l.poLineNo(), l.quantity(), l.unitPrice()))
                        .toList());
        try {
            InvoiceDetail created = createLocked(input, po, actor, InvoiceSource.EDI, event.messageId());
            eventPublisher.publishEvent(new EdiInvoiceProcessed(
                    event.messageId(), created.id(), created.invoiceNo(), created.supplierCode(), created.poNo(),
                    created.status().name(), actor, Instant.now()));
        } catch (InvoiceValidationException ex) {
            ediFailed(event, String.join("; ", ex.getFieldErrors().values()));
        } catch (InvalidInvoiceStateException ex) {
            ediFailed(event, ex.getMessage());
        }
    }

    private void ediFailed(InvoiceReceivedViaEdi event, String reason) {
        log.info("Inbound 810 message {} could not be turned into an invoice: {}", event.messageId(), reason);
        eventPublisher.publishEvent(new EdiInvoiceFailed(
                event.messageId(), event.invoiceNo(), event.supplierCode(), event.poNo(),
                reason.length() > REASON_MAX_LENGTH ? reason.substring(0, REASON_MAX_LENGTH) : reason,
                event.actor(), Instant.now()));
    }

    /** Validates and inserts under the caller's PO row lock; every domain check runs before the first write. */
    private InvoiceDetail createLocked(
            CreateInput input, PurchaseOrderSnapshot po, String actor, InvoiceSource source, Long ediMessageId) {
        String poNo = input.poNo();
        String supplierCode = input.supplierCode();
        String invoiceNo = input.invoiceNo();
        String currency = input.currency();

        Map<Integer, PurchaseOrderSnapshot.Line> poLines = new HashMap<>();
        po.lines().forEach(l -> poLines.put(l.lineNo(), l));
        validateLines(input.lines(), poLines);
        requireInvoiceable(po);

        if (mapper.countByInvoiceNo(supplierCode, invoiceNo) > 0) {
            throw duplicateInvoiceNo(supplierCode, invoiceNo);
        }

        long id = mapper.nextInvoiceId();
        List<InvoiceLine> lines = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (LineInput line : input.lines()) {
            BigDecimal amount = line.quantity().multiply(line.unitPrice())
                    .setScale(scaleOf(currency), RoundingMode.HALF_UP);
            total = total.add(amount);
            lines.add(new InvoiceLine(
                    null, id, line.poLineNo(), poLines.get(line.poLineNo()).itemCode(),
                    line.quantity(), line.unitPrice(), amount));
        }

        try {
            mapper.insertInvoice(
                    id, invoiceNo, supplierCode, poNo, input.invoiceDate(), currency, total, actor, source, ediMessageId);
        } catch (DuplicateKeyException ex) {
            throw duplicateInvoiceNo(supplierCode, invoiceNo);
        }
        for (InvoiceLine line : lines) {
            mapper.insertLine(id, line.poLineNo(), line.itemCode(), line.quantity(), line.unitPrice(), line.amount());
        }

        return runMatch(mapper.findById(id).orElseThrow(), po, actor);
    }

    Optional<InvoiceDetail> rematch(long id, Integer expectedVersion) {
        Optional<Invoice> existing = mapper.findById(id);
        if (existing.isEmpty()) {
            return Optional.empty();
        }
        PurchaseOrderSnapshot po = purchaseOrders.lockForInvoice(existing.get().poNo()).orElseThrow();
        // Re-read under the PO lock so status and version are current.
        Invoice invoice = mapper.findById(id).orElseThrow();
        checkVersion(invoice, expectedVersion);
        if (invoice.status() == InvoiceStatus.APPROVED_FOR_PAYMENT) {
            throw new InvalidInvoiceStateException(
                    "Invoices approved for payment cannot be rematched", "INVOICE_NOT_REMATCHABLE");
        }
        if (invoice.status() == InvoiceStatus.REJECTED) {
            throw new InvalidInvoiceStateException(
                    "Rejected invoices cannot be rematched", "INVOICE_NOT_REMATCHABLE");
        }
        requireInvoiceable(po);
        return Optional.of(runMatch(invoice, po, currentUserProvider.currentUser()));
    }

    Optional<InvoiceDetail> approvePayment(long id, Integer expectedVersion) {
        Optional<Invoice> existing = mapper.findById(id);
        if (existing.isEmpty()) {
            return Optional.empty();
        }
        Invoice invoice = existing.get();
        checkVersion(invoice, expectedVersion);
        if (invoice.status() != InvoiceStatus.MATCHED) {
            throw new InvalidInvoiceStateException(
                    "Only MATCHED invoices can be approved for payment", "INVOICE_NOT_MATCHED");
        }
        String actor = currentUserProvider.currentUser();
        if (mapper.approvePayment(id, invoice.version(), actor) == 0) {
            throw staleInvoice();
        }
        eventPublisher.publishEvent(new InvoiceApprovedForPayment(
                id, invoice.invoiceNo(), invoice.supplierCode(), invoice.poNo(), actor, Instant.now(), false, null));
        return get(id);
    }

    Optional<InvoiceDetail> releaseHold(long id, Integer expectedVersion, String comment) {
        Optional<Invoice> existing = mapper.findById(id);
        if (existing.isEmpty()) {
            return Optional.empty();
        }
        Invoice invoice = existing.get();
        checkVersion(invoice, expectedVersion);
        if (invoice.status() != InvoiceStatus.ON_HOLD) {
            throw new InvalidInvoiceStateException("Only ON_HOLD invoices can be released", "INVOICE_NOT_ON_HOLD");
        }
        String actor = currentUserProvider.currentUser();
        if (actor.equals(invoice.createdBy())) {
            throw new SelfReleaseNotAllowedException(
                    "The creator of an invoice cannot release its hold", "SELF_RELEASE_NOT_ALLOWED");
        }
        String trimmedComment = comment.trim();
        if (mapper.releaseHold(id, invoice.version(), actor, trimmedComment) == 0) {
            throw staleInvoice();
        }
        eventPublisher.publishEvent(new InvoiceApprovedForPayment(
                id, invoice.invoiceNo(), invoice.supplierCode(), invoice.poNo(), actor, Instant.now(), true,
                trimmedComment));
        return get(id);
    }

    Optional<InvoiceDetail> reject(long id, Integer expectedVersion, String comment) {
        Optional<Invoice> existing = mapper.findById(id);
        if (existing.isEmpty()) {
            return Optional.empty();
        }
        Invoice invoice = existing.get();
        checkVersion(invoice, expectedVersion);
        if (invoice.status() != InvoiceStatus.ON_HOLD) {
            throw new InvalidInvoiceStateException("Only ON_HOLD invoices can be rejected", "INVOICE_NOT_ON_HOLD");
        }
        String actor = currentUserProvider.currentUser();
        if (actor.equals(invoice.createdBy())) {
            throw new SelfReleaseNotAllowedException(
                    "The creator of an invoice cannot reject it", "SELF_REJECT_NOT_ALLOWED");
        }
        String trimmedComment = comment.trim();
        if (mapper.reject(id, invoice.version(), actor, trimmedComment) == 0) {
            throw staleInvoice();
        }
        eventPublisher.publishEvent(new InvoiceRejected(
                id, invoice.invoiceNo(), invoice.supplierCode(), invoice.poNo(), actor, Instant.now(),
                trimmedComment));
        return get(id);
    }

    @Transactional(readOnly = true)
    Optional<InvoiceDetail> get(long id) {
        return mapper.findById(id).map(header ->
                InvoiceDetail.of(header, mapper.findLinesByInvoiceId(id), parseMatch(header.matchResult())));
    }

    @Transactional(readOnly = true)
    InvoicePage list(String poNo, InvoiceStatus status, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String normalizedPoNo = poNo == null || poNo.isBlank() ? null : poNo.trim();

        long totalElements = mapper.countAll(normalizedPoNo, status);
        int totalPages = (int) Math.ceil((double) totalElements / safeSize);
        List<Invoice> content = totalElements == 0
                ? List.of()
                : mapper.findAll(normalizedPoNo, status, safeSize, safePage * safeSize);
        return new InvoicePage(content, safePage, safeSize, totalElements, totalPages);
    }

    @Transactional(readOnly = true)
    Optional<BillingProgress> billing(String poNo) {
        return purchaseOrders.findByPoNo(poNo).map(po -> {
            Map<Integer, BigDecimal> received = goodsReceipts.receivedQtyByPoLine(po.poNo());
            Map<Integer, BigDecimal> invoiced = invoicedByLine(po.poNo(), null);
            List<BillingProgress.Line> lines = po.lines().stream()
                    .map(l -> {
                        BigDecimal receivedQty = received.getOrDefault(l.lineNo(), BigDecimal.ZERO);
                        BigDecimal invoicedQty = invoiced.getOrDefault(l.lineNo(), BigDecimal.ZERO);
                        return new BillingProgress.Line(
                                l.lineNo(),
                                l.itemCode(),
                                l.orderedQty(),
                                receivedQty,
                                invoicedQty,
                                receivedQty.subtract(invoicedQty).max(BigDecimal.ZERO),
                                l.unitPrice());
                    })
                    .toList();
            return new BillingProgress(po.poNo(), po.status(), po.supplierCode(), po.currency(), lines);
        });
    }

    private InvoiceDetail runMatch(Invoice invoice, PurchaseOrderSnapshot po, String actor) {
        long id = invoice.id();
        MatchResult result = InvoiceMatcher.evaluate(
                po,
                invoice,
                mapper.findLinesByInvoiceId(id),
                goodsReceipts.receivedQtyByPoLine(invoice.poNo()),
                invoicedByLine(invoice.poNo(), id),
                priceTolerance);
        InvoiceStatus target = result.matched() ? InvoiceStatus.MATCHED : InvoiceStatus.ON_HOLD;

        if (mapper.applyMatch(id, invoice.version(), target, toJson(result)) == 0) {
            throw staleInvoice();
        }

        Instant now = Instant.now();
        if (result.matched()) {
            eventPublisher.publishEvent(new InvoiceMatched(
                    id, invoice.invoiceNo(), invoice.supplierCode(), invoice.poNo(), actor, now));
        } else {
            List<String> reasons = result.lines().stream()
                    .flatMap(l -> l.reasons().stream())
                    .distinct()
                    .map(MatchReason::name)
                    .toList();
            eventPublisher.publishEvent(new InvoicePutOnHold(
                    id, invoice.invoiceNo(), invoice.supplierCode(), invoice.poNo(), actor, now, reasons));
        }
        return get(id).orElseThrow();
    }

    private Map<Integer, BigDecimal> invoicedByLine(String poNo, Long upToInvoiceId) {
        Map<Integer, BigDecimal> invoiced = new HashMap<>();
        for (InvoicedQuantity q : mapper.sumInvoicedByPoNo(poNo, upToInvoiceId)) {
            invoiced.put(q.poLineNo(), q.invoicedQty());
        }
        return invoiced;
    }

    private static void requireInvoiceable(PurchaseOrderSnapshot po) {
        if (po.status() != PurchaseOrderStatus.PARTIALLY_RECEIVED && po.status() != PurchaseOrderStatus.RECEIVED) {
            throw new InvalidInvoiceStateException(
                    "Invoices can only be matched against PARTIALLY_RECEIVED or RECEIVED purchase orders",
                    "PO_NOT_INVOICEABLE");
        }
    }

    private static void checkVersion(Invoice invoice, Integer expectedVersion) {
        if (expectedVersion != null && expectedVersion != invoice.version()) {
            throw staleInvoice();
        }
    }

    private static InvalidInvoiceStateException staleInvoice() {
        return new InvalidInvoiceStateException(
                "The invoice was modified concurrently; reload and retry", "INVOICE_VERSION_CONFLICT");
    }

    private static InvalidInvoiceStateException duplicateInvoiceNo(String supplierCode, String invoiceNo) {
        return new InvalidInvoiceStateException(
                "Invoice " + invoiceNo + " already exists for supplier " + supplierCode, "DUPLICATE_INVOICE_NO");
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
            throw new InvoiceValidationException("Invoice validation failed", fieldErrors);
        }
    }

    private static int scaleOf(String currency) {
        try {
            return Math.max(Currency.getInstance(currency).getDefaultFractionDigits(), 0);
        } catch (IllegalArgumentException ex) {
            return 2;
        }
    }

    private String toJson(MatchResult result) {
        try {
            return objectMapper.writeValueAsString(result);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize match result", ex);
        }
    }

    private MatchResult parseMatch(String json) {
        if (json == null) {
            return null;
        }
        try {
            return objectMapper.readValue(json, MatchResult.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to parse stored match result", ex);
        }
    }
}
