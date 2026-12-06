package com.openscm.invoice;

import java.util.Collection;
import java.util.List;

/** Public read API of the invoice module for use by other modules. */
public interface InvoiceQuery {

    /** True when the supplier already has an invoice with this number (any status). */
    boolean existsInvoiceNo(String supplierCode, String invoiceNo);

    /** Every invoice registered against one of the given purchase orders (any size; empty input -> empty list). */
    List<InvoiceSummary> invoicesForPoNos(Collection<String> poNos);

    /** Current number of invoices per status; statuses without invoices are absent. */
    List<InvoiceStatusCount> countByStatus();
}
