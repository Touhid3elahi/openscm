package com.openscm.purchasing;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Purchase Order header together with its ordered lines. */
public record PurchaseOrderDetail(
        Long id,
        String poNo,
        String supplierCode,
        String plantCode,
        LocalDate orderDate,
        LocalDate requestedDeliveryDate,
        String remarks,
        PurchaseOrderStatus status,
        String currency,
        BigDecimal totalAmount,
        int version,
        String createdBy,
        String updatedBy,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        String approvedBy,
        LocalDateTime approvedAt,
        String rejectionReason,
        List<PurchaseOrderLine> lines) {

    static PurchaseOrderDetail of(PurchaseOrder header, List<PurchaseOrderLine> lines) {
        return new PurchaseOrderDetail(
                header.id(),
                header.poNo(),
                header.supplierCode(),
                header.plantCode(),
                header.orderDate(),
                header.requestedDeliveryDate(),
                header.remarks(),
                header.status(),
                header.currency(),
                header.totalAmount(),
                header.version(),
                header.createdBy(),
                header.updatedBy(),
                header.createdAt(),
                header.updatedAt(),
                header.approvedBy(),
                header.approvedAt(),
                header.rejectionReason(),
                lines);
    }
}
