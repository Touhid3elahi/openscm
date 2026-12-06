package com.openscm.receiving;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Public read API of the receiving module for use by other modules. */
public interface GoodsReceiptQuery {

    /** Cumulative quantity received per PO line number; lines without any receipt are absent. */
    Map<Integer, BigDecimal> receivedQtyByPoLine(String poNo);

    /** Number of goods receipts posted against the purchase order so far. */
    int receiptCount(String poNo);

    /**
     * Shipment nos of the order's portal shipments whose expected receipt was confirmed by a goods receipt (i.e. the
     * shipment has arrived; its quantity is part of {@link #receivedQtyByPoLine} from then on).
     */
    List<String> receivedShipmentNos(String poNo);

    /** Every goods receipt posted against one of the given purchase orders (any size; empty input -> empty list). */
    List<ReceiptSummary> receiptsForPoNos(Collection<String> poNos);

    /** Every expected receipt created from an accepted inbound ASN for one of the given purchase orders. */
    List<AsnSummary> asnsForPoNos(Collection<String> poNos);
}
