package com.openscm.purchasing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.Year;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.openscm.masterdata.MasterdataService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class PurchaseOrderService {

    private final PurchaseOrderMapper mapper;
    private final MasterdataService masterdata;

    PurchaseOrderService(PurchaseOrderMapper mapper, MasterdataService masterdata) {
        this.mapper = mapper;
        this.masterdata = masterdata;
    }

    record LineInput(String itemCode, BigDecimal quantity, BigDecimal unitPrice, LocalDate deliveryDate) {
    }

    record SaveInput(
            String supplierCode,
            String plantCode,
            LocalDate orderDate,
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
        List<ComputedLine> lines = validateAndCompute(supplierCode, plantCode, input.lines());
        BigDecimal totalAmount = sumAmounts(lines);

        long id = mapper.nextOrderId();
        String poNo = String.format("PO-%d-%06d", Year.now().getValue(), mapper.nextPoNoSeq());
        mapper.insertOrder(
                id,
                poNo,
                supplierCode,
                plantCode,
                input.orderDate(),
                PurchaseOrderStatus.DRAFT,
                currency,
                totalAmount);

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

        return get(poNo).orElseThrow();
    }

    Optional<PurchaseOrderDetail> update(String poNo, SaveInput input) {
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
        List<ComputedLine> lines = validateAndCompute(supplierCode, plantCode, input.lines());
        BigDecimal totalAmount = sumAmounts(lines);

        mapper.updateOrder(existing.id(), supplierCode, plantCode, input.orderDate(), currency, totalAmount);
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

        return get(poNo);
    }

    Optional<PurchaseOrderDetail> submit(String poNo) {
        Optional<PurchaseOrder> existingOpt = mapper.findByPoNo(poNo);
        if (existingOpt.isEmpty()) {
            return Optional.empty();
        }
        PurchaseOrder existing = existingOpt.get();
        if (existing.status() != PurchaseOrderStatus.DRAFT) {
            throw new InvalidPurchaseOrderStateException("Only DRAFT purchase orders can be submitted", poNo);
        }
        mapper.updateStatus(existing.id(), PurchaseOrderStatus.SUBMITTED);
        return get(poNo);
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

    private List<ComputedLine> validateAndCompute(String supplierCode, String plantCode, List<LineInput> lineInputs) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();

        if (masterdata.findSupplier(supplierCode).isEmpty()) {
            fieldErrors.put("supplierCode", "Unknown supplier: " + supplierCode);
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
            BigDecimal amount = line.quantity().multiply(line.unitPrice()).setScale(4, RoundingMode.HALF_UP);
            computed.add(new ComputedLine(i + 1, itemCode, line.quantity(), line.unitPrice(), amount, line.deliveryDate()));
        }

        if (!fieldErrors.isEmpty()) {
            throw new PurchaseOrderValidationException("Masterdata validation failed", fieldErrors);
        }
        return computed;
    }

    private static BigDecimal sumAmounts(List<ComputedLine> lines) {
        return lines.stream()
                .map(ComputedLine::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(4, RoundingMode.HALF_UP);
    }

    private static String normalizeCurrency(String currency) {
        if (currency == null || currency.isBlank()) {
            return "JPY";
        }
        return currency.trim().toUpperCase(Locale.ROOT);
    }
}
