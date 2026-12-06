package com.openscm.invoice;

/** Number of supplier invoices currently in one status. */
public record InvoiceStatusCount(InvoiceStatus status, long count) {
}
