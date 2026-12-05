package com.openscm.edi;

import java.util.List;

/** Paginated list of EDI messages. */
public record EdiMessagePage(
        List<EdiMessage> content,
        int page,
        int size,
        long totalElements,
        int totalPages) {
}
