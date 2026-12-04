package com.openscm.purchasing;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.openscm.identity.CurrentUserProvider;
import com.openscm.masterdata.MasterdataService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class PurchaseOrderService {

    private final PurchaseOrderMapper mapper;
    private final MasterdataService masterdata;
    private final CurrentUserProvider currentUserProvider;
    private final ApplicationEventPublisher eventPublisher;

    PurchaseOrderService(
            PurchaseOrderMapper mapper,
            MasterdataService masterdata,
            CurrentUserProvider currentUserProvider,
            ApplicationEventPublisher eventPublisher) {
        this.mapper = mapper;
        this.masterdata = masterdata;
        this.currentUserProvider = currentUserProvider;
        this.eventPublisher = eventPublisher;
    }

    record LineInput(String itemCode, BigDecimal quantity, BigDecimal unitPrice, LocalDate deliveryDate) {
    }

    record SaveInput(
            String supplierCode,
            String plantCode,
            LocalDate orderDate,
            LocalDate requestedDeliveryDate,
            String remarks,
            String currency,
            List<LineInput> lines) {
    }

    private record ComputedLine(
            int lineNo,
            String itemCode,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal amount,
            LocalDate deliveryDate) {
    }

    PurchaseOrderDetail create(SaveInput input) {
        String supplierCode = input.supplierCode().trim();
        String plantCode = input.plantCode().trim();
        String currency = normalizeCurrency(input.currency());
        String remarks = normalizeRemarks(input.remarks());
        String actor = currentUserProvider.currentUser();

        List<ComputedLine> lines = validateAndCompute(supplierCode, plantCode, currency, input.lines());
        BigDecimal totalAmount = sumAmounts(lines, currency);

        long id = mapper.nextOrderId();
        String poNo = String.format("PO-%d-%06d", Year.now().getValue(), mapper.nextPoNoSeq());
        mapper.insertOrder(
                id,
                poNo,
                supplierCode,
                plantCode,
                input.orderDate(),
                input.requestedDeliveryDate(),
                remarks,
                PurchaseOrderStatus.DRAFT,
                currency,
                totalAmount,
                actor,
                actor);

        for (ComputedLine line : lines) {
            mapper.insertLine(
                    id,
                    line.lineNo(),
                    line.itemCode(),
                    line.quantity(),
                    line.unitPrice(),
                    line.amount(),
                    line.deliveryDate());
        }

        eventPublisher.publishEvent(new PurchaseOrderCreated(id, poNo, actor, Instant.now()));
        return get(poNo).orElseThrow();
    }

    Optional<PurchaseOrderDetail> update(String poNo, int version, SaveInput input) {
        Optional<PurchaseOrder> existingOpt = mapper.findByPoNo(poNo);
        if (existingOpt.isEmpty()) {
            return Optional.empty();
        }
        PurchaseOrder existing = existingOpt.get();
        if (existing.status() != PurchaseOrderStatus.DRAFT) {
            throw new InvalidPurchaseOrderStateException("Only DRAFT purchase orders can be updated", poNo);
        }

        String supplierCode = input.supplierCode().trim();
        String plantCode = input.plantCode().trim();
        String currency = normalizeCurrency(input.currency());
        String remarks = normalizeRemarks(input.remarks());
        String actor = currentUserProvider.currentUser();

        List<ComputedLine> lines = validateAndCompute(supplierCode, plantCode, currency, input.lines());
        BigDecimal totalAmount = sumAmounts(lines, currency);

        int updated = mapper.updateOrder(
                existing.id(),
                version,
                supplierCode,
                plantCode,
                input.orderDate(),
                input.requestedDeliveryDate(),
                remarks,
                currency,
                totalAmount,
                actor);
        if (updated == 0) {
            throw new InvalidPurchaseOrderStateException(
                    "Purchase order was modified concurrently or is not in DRAFT status", poNo);
        }

        mapper.deleteLinesByPoId(existing.id());
        for (ComputedLine line : lines) {
            mapper.insertLine(
                    existing.id(),
                    line.lineNo(),
                    line.itemCode(),
                    line.quantity(),
                    line.unitPrice(),
                    line.amount(),
                    line.deliveryDate());
        }

        eventPublisher.publishEvent(new PurchaseOrderUpdated(existing.id(), poNo, actor, Instant.now()));
        return get(poNo);
    }

    Optional<PurchaseOrderDetail> submit(String poNo, int version) {
        Optional<PurchaseOrder> existingOpt = mapper.findByPoNo(poNo);
        if (existingOpt.isEmpty()) {
            return Optional.empty();
        }
        PurchaseOrder existing = existingOpt.get();
        if (existing.status() != PurchaseOrderStatus.DRAFT) {
            throw new InvalidPurchaseOrderStateException("Only DRAFT purchase orders can be submitted", poNo);
        }

        String actor = currentUserProvider.currentUser();
        int updated = mapper.updateStatus(existing.id(), version, PurchaseOrderStatus.SUBMITTED, actor);
        if (updated == 0) {
            throw new InvalidPurchaseOrderStateException(
                    "Purchase order was modified concurrently or is not in DRAFT status", poNo);
        }

        eventPublisher.publishEvent(new PurchaseOrderSubmitted(existing.id(), poNo, actor, Instant.now()));
        return get(poNo);
    }

    Optional<PurchaseOrderDetail> approve(String poNo, int version, String comment) {
        Optional<PurchaseOrder> existingOpt = mapper.findByPoNo(poNo);
        if (existingOpt.isEmpty()) {
            return Optional.empty();
        }
        PurchaseOrder existing = existingOpt.get();
        if (existing.status() != PurchaseOrderStatus.SUBMITTED) {
            throw new InvalidPurchaseOrderStateException("Only SUBMITTED purchase orders can be approved", poNo);
        }

        String actor = currentUserProvider.currentUser();
        requireNotCreator(existing, actor, "approve");

        int updated = mapper.approve(existing.id(), version, actor);
        if (updated == 0) {
            throw new InvalidPurchaseOrderStateException(
                    "Purchase order was modified concurrently or is not in SUBMITTED status", poNo);
        }

        eventPublisher.publishEvent(
                new PurchaseOrderApproved(existing.id(), poNo, actor, Instant.now(), normalizeRemarks(comment)));
        return get(poNo);
    }

    Optional<PurchaseOrderDetail> reject(String poNo, int version, String comment) {
        Optional<PurchaseOrder> existingOpt = mapper.findByPoNo(poNo);
        if (existingOpt.isEmpty()) {
            return Optional.empty();
        }
        PurchaseOrder existing = existingOpt.get();
        if (existing.status() != PurchaseOrderStatus.SUBMITTED) {
            throw new InvalidPurchaseOrderStateException("Only SUBMITTED purchase orders can be rejected", poNo);
        }

        String actor = currentUserProvider.currentUser();
        requireNotCreator(existing, actor, "reject");

        String reason = normalizeRemarks(comment);
        int updated = mapper.reject(existing.id(), version, reason, actor);
        if (updated == 0) {
            throw new InvalidPurchaseOrderStateException(
                    "Purchase order was modified concurrently or is not in SUBMITTED status", poNo);
        }

        eventPublisher.publishEvent(new PurchaseOrderRejected(existing.id(), poNo, actor, Instant.now(), reason));
        return get(poNo);
    }

    Optional<PurchaseOrderDetail> reopen(String poNo, int version) {
        Optional<PurchaseOrder> existingOpt = mapper.findByPoNo(poNo);
        if (existingOpt.isEmpty()) {
            return Optional.empty();
        }
        PurchaseOrder existing = existingOpt.get();
        if (existing.status() != PurchaseOrderStatus.REJECTED) {
            throw new InvalidPurchaseOrderStateException("Only REJECTED purchase orders can be reopened", poNo);
        }

        String actor = currentUserProvider.currentUser();
        int updated = mapper.reopen(existing.id(), version, actor);
        if (updated == 0) {
            throw new InvalidPurchaseOrderStateException(
                    "Purchase order was modified concurrently or is not in REJECTED status", poNo);
        }

        eventPublisher.publishEvent(new PurchaseOrderReopened(existing.id(), poNo, actor, Instant.now()));
        return get(poNo);
    }

    private static void requireNotCreator(PurchaseOrder existing, String actor, String action) {
        if (actor.equals(existing.createdBy())) {
            throw new SelfApprovalNotAllowedException(
                    "The purchase order creator cannot " + action + " their own purchase order",
                    existing.poNo());
        }
    }

    @Transactional(readOnly = true)
    Optional<PurchaseOrderDetail> get(String poNo) {
        return mapper.findByPoNo(poNo)
                .map(header -> PurchaseOrderDetail.of(header, mapper.findLinesByPoId(header.id())));
    }

    @Transactional(readOnly = true)
    PurchaseOrderPage list(
            String supplierCode,
            PurchaseOrderStatus status,
            LocalDate orderDateFrom,
            LocalDate orderDateTo,
            int page,
            int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String normalizedSupplier = supplierCode == null || supplierCode.isBlank() ? null : supplierCode.trim();

        long totalElements = mapper.countAll(normalizedSupplier, status, orderDateFrom, orderDateTo);
        int totalPages = (int) Math.ceil((double) totalElements / safeSize);
        List<PurchaseOrder> content = totalElements == 0
                ? List.of()
                : mapper.findAll(normalizedSupplier, status, orderDateFrom, orderDateTo, safeSize, safePage * safeSize);
        return new PurchaseOrderPage(content, safePage, safeSize, totalElements, totalPages);
    }

    private List<ComputedLine> validateAndCompute(
            String supplierCode,
            String plantCode,
            String currency,
            List<LineInput> lineInputs) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();

        if (masterdata.findActiveSupplier(supplierCode).isEmpty()) {
            fieldErrors.put("supplierCode", "Unknown or inactive supplier: " + supplierCode);
        }
        if (masterdata.findActivePlant(plantCode).isEmpty()) {
            fieldErrors.put("plantCode", "Unknown or inactive plant: " + plantCode);
        }

        List<ComputedLine> computed = new ArrayList<>(lineInputs.size());
        for (int i = 0; i < lineInputs.size(); i++) {
            LineInput line = lineInputs.get(i);
            String itemCode = line.itemCode().trim();
            if (masterdata.findActiveItem(itemCode).isEmpty()) {
                fieldErrors.put("lines[" + i + "].itemCode", "Unknown or inactive item: " + itemCode);
            }
            BigDecimal amount = CurrencyScale.round(line.quantity().multiply(line.unitPrice()), currency);
            computed.add(new ComputedLine(i + 1, itemCode, line.quantity(), line.unitPrice(), amount, line.deliveryDate()));
        }

        if (!fieldErrors.isEmpty()) {
            throw new PurchaseOrderValidationException("Masterdata validation failed", fieldErrors);
        }
        return computed;
    }

    private static BigDecimal sumAmounts(List<ComputedLine> lines, String currency) {
        BigDecimal sum = lines.stream()
                .map(ComputedLine::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return CurrencyScale.round(sum, currency);
    }

    private static String normalizeCurrency(String currency) {
        if (currency == null || currency.isBlank()) {
            return "JPY";
        }
        return currency.trim().toUpperCase(Locale.ROOT);
    }

    private static String normalizeRemarks(String remarks) {
        if (remarks == null || remarks.isBlank()) {
            return null;
        }
        return remarks.trim();
    }
}
