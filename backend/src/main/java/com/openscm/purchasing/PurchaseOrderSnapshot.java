package com.openscm.purchasing;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Read-only view of a Purchase Order exposed to other modules. */
public record PurchaseOrderSnapshot(
        String poNo,
        PurchaseOrderStatus status,
        String supplierCode,
        String plantCode,
        String currency,
        List<Line> lines,
        LocalDate orderDate,
        LocalDate requestedDeliveryDate,
        String remarks) {

    /** Ordered line of a Purchase Order. */
    public record Line(int lineNo, String itemCode, BigDecimal orderedQty, BigDecimal unitPrice) {
    }
}
