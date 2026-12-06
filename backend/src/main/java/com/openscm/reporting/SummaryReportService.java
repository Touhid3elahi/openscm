package com.openscm.reporting;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import com.openscm.edi.EdiMessageQuery;
import com.openscm.invoice.InvoiceQuery;
import com.openscm.purchasing.PurchaseOrderQuery;
import org.springframework.stereotype.Service;

/** Builds the status summary from the other modules' public query interfaces. */
@Service
class SummaryReportService {

    /** EDI counts cover a rolling window: messages whose created_at is at or after now minus this many days. */
    static final int EDI_WINDOW_DAYS = 30;

    private final PurchaseOrderQuery purchaseOrderQuery;
    private final InvoiceQuery invoiceQuery;
    private final EdiMessageQuery ediMessageQuery;
    private final Clock clock;

    SummaryReportService(PurchaseOrderQuery purchaseOrderQuery, InvoiceQuery invoiceQuery,
            EdiMessageQuery ediMessageQuery) {
        this.purchaseOrderQuery = purchaseOrderQuery;
        this.invoiceQuery = invoiceQuery;
        this.ediMessageQuery = ediMessageQuery;
        // edi_message.created_at is the database's CURRENT_TIMESTAMP; the app server and DB are assumed to share a
        // time zone (as for every other timestamp in OpenSCM).
        this.clock = Clock.systemDefaultZone();
    }

    ReportSummary summary() {
        LocalDateTime since = LocalDateTime.now(clock).minusDays(EDI_WINDOW_DAYS);
        List<ReportSummary.StatusCount> orders = purchaseOrderQuery.countByStatus().stream()
                .map(c -> new ReportSummary.StatusCount(c.status().name(), c.count()))
                .toList();
        List<ReportSummary.StatusCount> invoices = invoiceQuery.countByStatus().stream()
                .map(c -> new ReportSummary.StatusCount(c.status().name(), c.count()))
                .toList();
        List<ReportSummary.EdiCount> edi = ediMessageQuery.countByTypeAndStatusSince(since).stream()
                .map(c -> new ReportSummary.EdiCount(
                        c.direction().name(), c.transactionSet(), c.status().name(), c.count()))
                .toList();
        return new ReportSummary(orders, invoices, since, edi);
    }
}
