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
        PurchaseOrderStatus status,
        String currency,
        BigDecimal totalAmount,
        int version,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<PurchaseOrderLine> lines) {

    static PurchaseOrderDetail of(PurchaseOrder header, List<PurchaseOrderLine> lines) {
        return new PurchaseOrderDetail(
                header.id(),
                header.poNo(),
                header.supplierCode(),
                header.plantCode(),
                header.orderDate(),
                header.status(),
                header.currency(),
                header.totalAmount(),
                header.version(),
                header.createdAt(),
                header.updatedAt(),
                lines);
    }
}
