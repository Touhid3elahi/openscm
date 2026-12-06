package com.openscm.purchasing;

import java.time.LocalDate;
import java.util.List;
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

    /**
     * Same pessimistic row lock as {@link #lockForReceipt}, taken by the shipping module while it packs and
     * confirms supplier shipments so concurrent confirmations cannot over-ship. Requires an active transaction.
     */
    Optional<PurchaseOrderSnapshot> lockForShipment(String poNo);

    /** Read-only report rows of every order whose order date lies in [from, to] (both inclusive), any status. */
    List<PurchaseOrderReportRow> findForReport(LocalDate from, LocalDate to);

    /** Current number of orders per status; statuses without orders are absent. */
    List<PurchaseOrderStatusCount> countByStatus();
}
