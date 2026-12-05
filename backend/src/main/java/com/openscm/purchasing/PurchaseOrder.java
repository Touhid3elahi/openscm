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
        String rejectionReason) {
}
