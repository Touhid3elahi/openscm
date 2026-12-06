package com.openscm.edi;

import java.time.LocalDateTime;

/** A stored EDI interchange. {@code payload} is null in list results and loaded only for a single message. */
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
        String errorText) {
}
