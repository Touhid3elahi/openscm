package com.openscm.purchasing;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Purchase Order header summary. */
public record PurchaseOrder(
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
        LocalDateTime updatedAt) {
}
