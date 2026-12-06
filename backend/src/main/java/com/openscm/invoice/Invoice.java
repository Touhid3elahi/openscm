package com.openscm.invoice;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonIgnore;

/** Supplier invoice header. */
public record Invoice(
        Long id,
        String invoiceNo,
        String supplierCode,
        String poNo,
        LocalDate invoiceDate,
        String currency,
        BigDecimal totalAmount,
        InvoiceStatus status,
        @JsonIgnore String matchResult,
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
        InvoiceSource source,
        Long ediMessageId) {
}
