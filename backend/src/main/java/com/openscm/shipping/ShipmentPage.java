package com.openscm.shipping;

import java.util.List;

/** Paginated list of shipments. */
public record ShipmentPage(List<ShipmentSummary> content, int page, int size, long totalElements, int totalPages) {
}
