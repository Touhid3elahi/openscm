package com.openscm.receiving;

import java.util.List;

/** Paginated list of goods receipts. */
public record GoodsReceiptPage(
        List<GoodsReceipt> content,
        int page,
        int size,
        long totalElements,
        int totalPages) {
}