package com.openscm.invoice;

import java.math.BigDecimal;

/** Quantity and price billed for one purchase order line. */
public record InvoiceLine(
        Long id,
        Long invoiceId,
        int poLineNo,
        String itemCode,
        BigDecimal quantity,
        BigDecimal unitPrice,
        BigDecimal amount) {
}
