package com.openscm.invoice;

import java.util.List;

/** Paginated list of invoices. */
public record InvoicePage(
        List<Invoice> content,
        int page,
        int size,
        long totalElements,
        int totalPages) {
}
