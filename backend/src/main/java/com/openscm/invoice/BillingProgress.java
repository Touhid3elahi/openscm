package com.openscm.invoice;

import java.math.BigDecimal;
import java.util.List;

import com.openscm.purchasing.PurchaseOrderStatus;

/** Ordered / received / already invoiced quantities per PO line, used to prefill a new invoice. */
public record BillingProgress(
        String poNo,
        PurchaseOrderStatus status,
        String supplierCode,
        String currency,
        List<Line> lines) {

    public record Line(
            int poLineNo,
            String itemCode,
            BigDecimal orderedQty,
            BigDecimal receivedQty,
            BigDecimal invoicedQty,
            BigDecimal billableQty,
            BigDecimal poUnitPrice) {
    }
}
