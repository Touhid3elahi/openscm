package com.openscm.receiving;

import java.math.BigDecimal;
import java.util.Map;

/** Public read API of the receiving module for use by other modules. */
public interface GoodsReceiptQuery {

    /** Cumulative quantity received per PO line number; lines without any receipt are absent. */
    Map<Integer, BigDecimal> receivedQtyByPoLine(String poNo);
}
