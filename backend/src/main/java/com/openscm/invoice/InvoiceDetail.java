package com.openscm.invoice;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Invoice header with its lines and the latest 3-way match evidence. */
public record InvoiceDetail(
        Long id,
        String invoiceNo,
        String supplierCode,
        String poNo,
        LocalDate invoiceDate,
        String currency,
        BigDecimal totalAmount,
        InvoiceStatus status,
        LocalDateTime matchedAt,
        String approvedBy,
        LocalDateTime approvedAt,
        String releaseComment,
        String rejectedBy,
        LocalDateTime rejectedAt,
        String rejectComment,
        String createdBy,
        LocalDateTime createdAt,
        int version,
        List<InvoiceLine> lines,
        MatchResult match) {

    static InvoiceDetail of(Invoice header, List<InvoiceLine> lines, MatchResult match) {
        return new InvoiceDetail(
                header.id(),
                header.invoiceNo(),
                header.supplierCode(),
                header.poNo(),
                header.invoiceDate(),
                header.currency(),
                header.totalAmount(),
                header.status(),
                header.matchedAt(),
                header.approvedBy(),
                header.approvedAt(),
                header.releaseComment(),
                header.rejectedBy(),
                header.rejectedAt(),
                header.rejectComment(),
                header.createdBy(),
                header.createdAt(),
                header.version(),
                lines,
                match);
    }
}
