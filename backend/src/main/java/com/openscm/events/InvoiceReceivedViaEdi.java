package com.openscm.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Published by the edi module when an inbound X12 810 (invoice) passed validation. The invoice module creates the
 * supplier invoice from it (source EDI, linked to {@code messageId}) and runs the normal 3-way match.
 * {@code currency} is the CUR02 currency, or the purchase order's when the file had no CUR segment.
 */
public record InvoiceReceivedViaEdi(
        Long messageId,
        String invoiceNo,
        String supplierCode,
        String poNo,
        LocalDate invoiceDate,
        String currency,
        BigDecimal totalAmount,
        String actor,
        Instant occurredAt,
        List<Line> lines) {

    /** One IT1 line of the invoice. */
    public record Line(int poLineNo, BigDecimal quantity, BigDecimal unitPrice) {
    }
}
