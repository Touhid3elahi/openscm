package com.openscm.edi;

import java.time.LocalDateTime;

/**
 * A stored EDI interchange. {@code payload} is null in list results and loaded only for a single message.
 * {@code invoiceNo}/{@code supplierCode} are set for inbound 810s, {@code invoiceId} once the invoice exists.
 * {@code relatedMessageId} is set for an outbound 997: the inbound message it acknowledges.
 */
public record EdiMessage(
        Long id,
        EdiDirection direction,
        String transactionSet,
        String poNo,
        String controlNumber,
        EdiStatus status,
        String payload,
        LocalDateTime createdAt,
        String shipmentId,
        String errorText,
        String invoiceNo,
        String supplierCode,
        Long invoiceId,
        Long relatedMessageId) {
}
