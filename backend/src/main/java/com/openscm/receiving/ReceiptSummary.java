package com.openscm.receiving;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Read-only summary of one goods receipt for reporting: {@code receivedQty} is the sum over its lines. */
public record ReceiptSummary(String grNo, String poNo, LocalDate receivedDate, BigDecimal receivedQty) {
}
