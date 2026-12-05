package com.openscm.purchasing;

import java.util.Optional;

/** Public read API of the purchasing module for use by other modules. */
public interface PurchaseOrderQuery {

    Optional<PurchaseOrderSnapshot> findByPoNo(String poNo);

    /**
     * Like {@link #findByPoNo} but takes a pessimistic row lock (SELECT ... FOR UPDATE) held until the caller's
     * transaction ends, serializing concurrent receipts against the same order. Requires an active transaction.
     */
    Optional<PurchaseOrderSnapshot> lockForReceipt(String poNo);

    /**
     * Same pessimistic row lock as {@link #lockForReceipt}, taken by invoice matching so concurrent invoices (and
     * rematches) against the same order cannot over-bill. Requires an active transaction.
     */
    Optional<PurchaseOrderSnapshot> lockForInvoice(String poNo);
}
