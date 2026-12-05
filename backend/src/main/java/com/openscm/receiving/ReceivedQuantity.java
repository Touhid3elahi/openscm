package com.openscm.receiving;

import java.math.BigDecimal;

/** Cumulative quantity received for one purchase order line. */
record ReceivedQuantity(int poLineNo, BigDecimal receivedQty) {
}