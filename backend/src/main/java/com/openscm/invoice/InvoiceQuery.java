package com.openscm.invoice;

/** Public read API of the invoice module for use by other modules. */
public interface InvoiceQuery {

    /** True when the supplier already has an invoice with this number (any status). */
    boolean existsInvoiceNo(String supplierCode, String invoiceNo);
}
