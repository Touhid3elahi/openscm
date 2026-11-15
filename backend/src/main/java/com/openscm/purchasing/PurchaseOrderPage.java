package com.openscm.purchasing;

import java.util.List;

/** Paginated list of Purchase Orders. */
public record PurchaseOrderPage(
        List<PurchaseOrder> content,
        int page,
        int size,
        long totalElements,
        int totalPages) {
}
