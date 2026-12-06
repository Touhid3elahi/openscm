package com.openscm.purchasing;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Read-only header figures of one purchase order for reporting. {@code orderedQty} is the sum of all line
 * quantities; {@code submittedAt} is the last DRAFT -> SUBMITTED transition (NULL for orders submitted before V16).
 */
public record PurchaseOrderReportRow(
        String poNo,
        String supplierCode,
        PurchaseOrderStatus status,
        String currency,
        BigDecimal totalAmount,
        BigDecimal orderedQty,
        LocalDate orderDate,
        LocalDate requestedDeliveryDate,
        LocalDateTime submittedAt,
        LocalDateTime approvedAt) {
}
