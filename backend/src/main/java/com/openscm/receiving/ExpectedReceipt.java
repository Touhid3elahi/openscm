package com.openscm.receiving;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Header of an expected receipt created from an inbound ASN. Lines are loaded separately. */
public record ExpectedReceipt(
        Long id,
        String poNo,
        String shipmentId,
        LocalDate shipDate,
        Long ediMessageId,
        String status,
        String grNo,
        String confirmedBy,
        LocalDateTime confirmedAt,
        LocalDateTime createdAt,
        int version) {
}
