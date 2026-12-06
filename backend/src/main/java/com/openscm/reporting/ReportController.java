package com.openscm.reporting;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Read-only reporting endpoints for the dashboard. */
@RestController
@RequestMapping("/api/reports")
class ReportController {

    private final SupplierReportService supplierReportService;
    private final SummaryReportService summaryReportService;

    ReportController(SupplierReportService supplierReportService, SummaryReportService summaryReportService) {
        this.supplierReportService = supplierReportService;
        this.summaryReportService = summaryReportService;
    }

    /** Both bounds inclusive (order date); defaults: to = today, from = to - 89 days (90 days). */
    @GetMapping("/suppliers")
    SupplierReport suppliers(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return supplierReportService.report(from, to);
    }

    @GetMapping("/summary")
    ReportSummary summary() {
        return summaryReportService.summary();
    }
}
