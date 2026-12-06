package com.openscm.reporting;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.openscm.invoice.InvoiceQuery;
import com.openscm.invoice.InvoiceSummary;
import com.openscm.masterdata.MasterdataService;
import com.openscm.masterdata.Supplier;
import com.openscm.purchasing.PurchaseOrderQuery;
import com.openscm.purchasing.PurchaseOrderReportRow;
import com.openscm.purchasing.PurchaseOrderStatus;
import com.openscm.receiving.AsnSummary;
import com.openscm.receiving.GoodsReceiptQuery;
import com.openscm.receiving.ReceiptSummary;
import org.springframework.stereotype.Service;

/**
 * Supplier performance report. All figures are read through public query interfaces only.
 *
 * <p><b>Cohort.</b> A report covers the <em>issued</em> purchase orders (status {@code APPROVED},
 * {@code PARTIALLY_RECEIVED} or {@code RECEIVED}) whose {@code order_date} lies in [from, to], both bounds
 * inclusive. {@code DRAFT}, {@code SUBMITTED} and {@code REJECTED} orders were never sent to the supplier and are
 * left out. Every metric is computed over the receipts, invoices and ASNs of those orders, whatever their own dates
 * (so a receipt posted after {@code to} still counts for an order placed inside the range). Rows are attributed to
 * the order's supplier.
 *
 * <ul>
 *   <li><b>poCount</b>: number of orders in the cohort.</li>
 *   <li><b>poAmounts</b>: sum of the order totals per currency (sorted by currency). Currencies are never added
 *       together and nothing is converted.</li>
 *   <li><b>onTimeDeliveryRate</b>: goods receipts with {@code received_date <= requested_delivery_date} of the order
 *       / all goods receipts; each receipt counts once (partial deliveries count individually). Receipts of orders
 *       without a requested delivery date are not counted at all.</li>
 *   <li><b>fillRate</b>: total received quantity / total ordered quantity over all lines of the cohort (to date, so
 *       open orders lower it). Over-receipt is rejected by receiving, so it never exceeds 1.</li>
 *   <li><b>invoiceHoldRate</b>: invoices that were held by the 3-way match (still {@code ON_HOLD}, {@code REJECTED},
 *       or released from hold) / all invoices of the cohort (see {@link InvoiceSummary#held()}).</li>
 *   <li><b>avgApprovalLeadTimeHours</b>: mean of {@code approved_at - submitted_at} in hours (scale 2, HALF_UP) over
 *       orders where both timestamps exist; the last submission counts after a reject/reopen. Orders submitted
 *       before V16 have no {@code submitted_at} and are skipped.</li>
 *   <li><b>asnExceptionRate</b>: accepted inbound ASNs (expected receipts) with at least one {@code EXCEPTION} line /
 *       all accepted ASNs of the cohort. Files rejected at intake (edi {@code FAILED}) create no expected receipt
 *       and are not counted.</li>
 * </ul>
 * A rate whose denominator is zero is {@code null} ("no data"), never 0 or 1.
 */
@Service
class SupplierReportService {

    /** Default range when the caller gives no {@code from}: 90 days ending at {@code to} (both inclusive). */
    static final int DEFAULT_RANGE_DAYS = 90;
    /** Longest accepted range (inclusive day count), to bound the amount of data read in one request. */
    static final int MAX_RANGE_DAYS = 1096;

    private static final Set<PurchaseOrderStatus> ISSUED = EnumSet.of(
            PurchaseOrderStatus.APPROVED, PurchaseOrderStatus.PARTIALLY_RECEIVED, PurchaseOrderStatus.RECEIVED);
    private static final int RATE_SCALE = 4;
    private static final int HOURS_SCALE = 2;
    private static final BigDecimal SECONDS_PER_HOUR = BigDecimal.valueOf(3600);

    private final PurchaseOrderQuery purchaseOrderQuery;
    private final GoodsReceiptQuery goodsReceiptQuery;
    private final InvoiceQuery invoiceQuery;
    private final MasterdataService masterdata;
    private final Clock clock = Clock.systemDefaultZone();

    SupplierReportService(PurchaseOrderQuery purchaseOrderQuery, GoodsReceiptQuery goodsReceiptQuery,
            InvoiceQuery invoiceQuery, MasterdataService masterdata) {
        this.purchaseOrderQuery = purchaseOrderQuery;
        this.goodsReceiptQuery = goodsReceiptQuery;
        this.invoiceQuery = invoiceQuery;
        this.masterdata = masterdata;
    }

    SupplierReport report(LocalDate fromParam, LocalDate toParam) {
        LocalDate to = toParam != null ? toParam : LocalDate.now(clock);
        LocalDate from = fromParam != null ? fromParam : to.minusDays(DEFAULT_RANGE_DAYS - 1);
        if (from.isAfter(to)) {
            throw new InvalidReportRangeException("'from' must not be after 'to'");
        }
        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_RANGE_DAYS) {
            throw new InvalidReportRangeException("Report range must not exceed " + MAX_RANGE_DAYS + " days");
        }

        List<PurchaseOrderReportRow> orders = purchaseOrderQuery.findForReport(from, to).stream()
                .filter(o -> ISSUED.contains(o.status()))
                .toList();
        List<String> poNos = orders.stream().map(PurchaseOrderReportRow::poNo).toList();
        Map<String, List<ReceiptSummary>> receipts = byPoNo(goodsReceiptQuery.receiptsForPoNos(poNos),
                ReceiptSummary::poNo);
        Map<String, List<InvoiceSummary>> invoices = byPoNo(invoiceQuery.invoicesForPoNos(poNos),
                InvoiceSummary::poNo);
        Map<String, List<AsnSummary>> asns = byPoNo(goodsReceiptQuery.asnsForPoNos(poNos), AsnSummary::poNo);

        Map<String, Accumulator> bySupplier = new TreeMap<>();
        Accumulator totals = new Accumulator();
        for (PurchaseOrderReportRow order : orders) {
            Accumulator supplier = bySupplier.computeIfAbsent(order.supplierCode(), k -> new Accumulator());
            for (Accumulator acc : List.of(supplier, totals)) {
                acc.add(order,
                        receipts.getOrDefault(order.poNo(), List.of()),
                        invoices.getOrDefault(order.poNo(), List.of()),
                        asns.getOrDefault(order.poNo(), List.of()));
            }
        }

        List<SupplierPerformance> rows = new ArrayList<>();
        bySupplier.forEach((code, acc) -> rows.add(acc.toPerformance(code,
                masterdata.findActiveSupplier(code).map(Supplier::name).orElse(null))));
        return new SupplierReport(from, to, rows, totals.toPerformance(null, null));
    }

    private static <T> Map<String, List<T>> byPoNo(List<T> rows, Function<T, String> poNo) {
        return rows.stream().collect(Collectors.groupingBy(poNo));
    }

    /** ratio = numerator / denominator with scale 4 HALF_UP; null when the denominator is zero. */
    static BigDecimal rate(BigDecimal numerator, BigDecimal denominator) {
        if (denominator.signum() == 0) {
            return null;
        }
        return numerator.divide(denominator, RATE_SCALE, RoundingMode.HALF_UP);
    }

    static BigDecimal rate(int numerator, int denominator) {
        return rate(BigDecimal.valueOf(numerator), BigDecimal.valueOf(denominator));
    }

    /** Running sums for one supplier (or the totals row). */
    private static final class Accumulator {
        int poCount;
        final Map<String, BigDecimal> amounts = new TreeMap<>();
        int receiptCount;
        int onTimeReceiptCount;
        BigDecimal orderedQty = BigDecimal.ZERO;
        BigDecimal receivedQty = BigDecimal.ZERO;
        int invoiceCount;
        int heldInvoiceCount;
        int approvalCount;
        long approvalSeconds;
        int asnCount;
        int asnExceptionCount;

        void add(PurchaseOrderReportRow order, List<ReceiptSummary> receipts, List<InvoiceSummary> invoices,
                List<AsnSummary> asns) {
            poCount++;
            amounts.merge(order.currency(), order.totalAmount(), BigDecimal::add);
            orderedQty = orderedQty.add(order.orderedQty());
            for (ReceiptSummary receipt : receipts) {
                receivedQty = receivedQty.add(receipt.receivedQty());
                if (order.requestedDeliveryDate() != null) {
                    receiptCount++;
                    if (!receipt.receivedDate().isAfter(order.requestedDeliveryDate())) {
                        onTimeReceiptCount++;
                    }
                }
            }
            for (InvoiceSummary invoice : invoices) {
                invoiceCount++;
                if (invoice.held()) {
                    heldInvoiceCount++;
                }
            }
            if (order.submittedAt() != null && order.approvedAt() != null
                    && !order.approvedAt().isBefore(order.submittedAt())) {
                approvalCount++;
                approvalSeconds += Duration.between(order.submittedAt(), order.approvedAt()).toSeconds();
            }
            for (AsnSummary asn : asns) {
                asnCount++;
                if (asn.exceptionLineCount() > 0) {
                    asnExceptionCount++;
                }
            }
        }

        SupplierPerformance toPerformance(String supplierCode, String supplierName) {
            List<CurrencyAmount> poAmounts = new ArrayList<>();
            amounts.forEach((currency, amount) -> poAmounts.add(new CurrencyAmount(currency, amount)));
            BigDecimal avgHours = approvalCount == 0 ? null
                    : BigDecimal.valueOf(approvalSeconds)
                            .divide(BigDecimal.valueOf(approvalCount).multiply(SECONDS_PER_HOUR), HOURS_SCALE,
                                    RoundingMode.HALF_UP);
            return new SupplierPerformance(
                    supplierCode,
                    supplierName,
                    poCount,
                    poAmounts,
                    receiptCount,
                    onTimeReceiptCount,
                    rate(onTimeReceiptCount, receiptCount),
                    orderedQty,
                    receivedQty,
                    rate(receivedQty, orderedQty),
                    invoiceCount,
                    heldInvoiceCount,
                    rate(heldInvoiceCount, invoiceCount),
                    approvalCount,
                    avgHours,
                    asnCount,
                    asnExceptionCount,
                    rate(asnExceptionCount, asnCount));
        }
    }
}
