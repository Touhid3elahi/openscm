package com.openscm.reporting;

import java.time.LocalDate;
import java.util.List;

/** Response of GET /api/reports/suppliers: one row per supplier with orders in [from, to] plus the totals row. */
public record SupplierReport(LocalDate from, LocalDate to, List<SupplierPerformance> suppliers, SupplierPerformance totals) {
}
