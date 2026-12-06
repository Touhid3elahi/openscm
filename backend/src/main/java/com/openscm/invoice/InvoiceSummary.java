package com.openscm.invoice;

/**
 * Read-only summary of one supplier invoice for reporting. {@code held} is true when the invoice failed the 3-way
 * match and is still {@code ON_HOLD}, or was resolved from hold ({@code REJECTED}, or {@code APPROVED_FOR_PAYMENT}
 * via release-hold, i.e. with a release comment). A held invoice that a later rematch turned {@code MATCHED} is not
 * counted: the status history is not kept.
 */
public record InvoiceSummary(long id, String poNo, String supplierCode, InvoiceStatus status, boolean held) {
}
