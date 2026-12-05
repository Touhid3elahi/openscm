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
}
