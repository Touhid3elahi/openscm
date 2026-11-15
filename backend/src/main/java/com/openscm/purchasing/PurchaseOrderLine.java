package com.openscm.purchasing;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Individual line item on a Purchase Order. */
public record PurchaseOrderLine(
        Long id,
        Long poId,
        int lineNo,
        String itemCode,
        BigDecimal quantity,
        BigDecimal unitPrice,
        BigDecimal amount,
        LocalDate deliveryDate) {
}
