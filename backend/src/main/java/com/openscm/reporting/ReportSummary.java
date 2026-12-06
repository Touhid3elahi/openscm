package com.openscm.reporting;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Response of GET /api/reports/summary: current purchase order and invoice counts per status (all time, a snapshot)
 * and EDI message counts per direction / transaction set / status for messages created at or after
 * {@code ediSince} (now minus 30 days).
 */
public record ReportSummary(
        List<StatusCount> purchaseOrders,
        List<StatusCount> invoices,
        LocalDateTime ediSince,
        List<EdiCount> ediMessages) {

    /** Number of documents in one status. */
    public record StatusCount(String status, long count) {
    }

    /** Number of EDI messages for one direction, transaction set and status. */
    public record EdiCount(String direction, String transactionSet, String status, long count) {
    }
}
