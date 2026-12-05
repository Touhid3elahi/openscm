package com.openscm.receiving;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Goods receipt header together with its lines. */
public record GoodsReceiptDetail(
        Long id,
        String grNo,
        String poNo,
        LocalDate receivedDate,
        String receivedBy,
        String remarks,
        LocalDateTime createdAt,
        int version,
        List<GoodsReceiptLine> lines) {

    static GoodsReceiptDetail of(GoodsReceipt header, List<GoodsReceiptLine> lines) {
        return new GoodsReceiptDetail(
                header.id(),
                header.grNo(),
                header.poNo(),
                header.receivedDate(),
                header.receivedBy(),
                header.remarks(),
                header.createdAt(),
                header.version(),
                lines);
    }
}