package com.openscm.edi;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * One EDI message with its parse errors and the parsed view of the stored file: {@code parsed} for an inbound 856,
 * {@code parsedInvoice} for an inbound 810 (both null otherwise). {@code acknowledgment} is the outbound 997 for an
 * inbound message once it was generated (null before that, for unreadable envelopes and for outbound messages).
 */
public record EdiMessageDetail(EdiMessage message, List<String> errors, ParsedAsn parsed, ParsedInvoice parsedInvoice,
                               Acknowledgment acknowledgment) {

    /** The 997 message: {@code code} is its AK5 value (A accepted, E accepted with errors, R rejected). */
    public record Acknowledgment(Long id, String controlNumber, String code, LocalDateTime createdAt) {
    }

    public record ParsedAsn(String shipmentId, LocalDate shipDate, String poNo, List<ParsedLine> lines) {
    }

    public record ParsedLine(int position, Integer poLineNo, String itemCode, BigDecimal shippedQty) {
    }

    /** {@code currency} is null when the file had no CUR segment (the PO currency applies). */
    public record ParsedInvoice(String invoiceNo, LocalDate invoiceDate, String poNo, String supplierCode,
                                String currency, BigDecimal totalAmount, List<ParsedInvoiceLine> lines) {
    }

    public record ParsedInvoiceLine(int position, int poLineNo, BigDecimal quantity, String unitOfMeasure,
                                    BigDecimal unitPrice, String buyerPart) {
    }
}
