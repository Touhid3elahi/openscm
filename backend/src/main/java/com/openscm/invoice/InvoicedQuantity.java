package com.openscm.invoice;

import java.math.BigDecimal;

/** Cumulative quantity invoiced for one purchase order line. */
record InvoicedQuantity(int poLineNo, BigDecimal invoicedQty) {
}
