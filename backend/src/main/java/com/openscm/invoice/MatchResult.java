package com.openscm.invoice;

import java.math.BigDecimal;
import java.util.List;

/**
 * Evidence of one 3-way match run, stored as JSON in {@code supplier_invoice.match_result}. {@code invoicedQty} is
 * cumulative over this invoice and the earlier invoices of the same purchase order.
 */
public record MatchResult(boolean matched, List<Line> lines) {

    public record Line(
            int poLineNo,
            String itemCode,
            BigDecimal orderedQty,
            BigDecimal receivedQty,
            BigDecimal invoicedQty,
            BigDecimal poUnitPrice,
            BigDecimal invoiceUnitPrice,
            List<MatchReason> reasons) {
    }
}
