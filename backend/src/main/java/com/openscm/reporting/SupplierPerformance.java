package com.openscm.reporting;

import java.math.BigDecimal;
import java.util.List;

/**
 * Performance figures of one supplier (or, with {@code supplierCode} null, of all suppliers together) over the
 * purchase orders of a report range. Rates are ratios 0..1 with scale 4 (HALF_UP) and are null when their
 * denominator is zero; the raw numerators and denominators are returned next to them. See
 * {@link SupplierReportService} for the exact definitions.
 */
public record SupplierPerformance(
        String supplierCode,
        String supplierName,
        int poCount,
        List<CurrencyAmount> poAmounts,
        int receiptCount,
        int onTimeReceiptCount,
        BigDecimal onTimeDeliveryRate,
        BigDecimal orderedQty,
        BigDecimal receivedQty,
        BigDecimal fillRate,
        int invoiceCount,
        int heldInvoiceCount,
        BigDecimal invoiceHoldRate,
        int approvalCount,
        BigDecimal avgApprovalLeadTimeHours,
        int asnCount,
        int asnExceptionCount,
        BigDecimal asnExceptionRate) {
}
