package com.openscm.receiving;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Expected receipt (from an ASN) with its lines. */
public record ExpectedReceiptDetail(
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
        int version,
        List<ExpectedReceiptLine> lines) {

    static ExpectedReceiptDetail of(ExpectedReceipt h, List<ExpectedReceiptLine> lines) {
        return new ExpectedReceiptDetail(h.id(), h.poNo(), h.shipmentId(), h.shipDate(), h.ediMessageId(),
                h.status(), h.grNo(), h.confirmedBy(), h.confirmedAt(), h.createdAt(), h.version(), lines);
    }
}
