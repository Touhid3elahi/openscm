package com.openscm.receiving;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Goods receipt header. */
public record GoodsReceipt(
        Long id,
        String grNo,
        String poNo,
        LocalDate receivedDate,
        String receivedBy,
        String remarks,
        LocalDateTime createdAt,
        int version) {
}