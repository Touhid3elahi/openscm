package com.openscm.receiving;

import java.math.BigDecimal;
import java.util.List;

class OverReceiptException extends RuntimeException {

    record LineViolation(
            int poLineNo,
            String itemCode,
            BigDecimal orderedQty,
            BigDecimal alreadyReceivedQty,
            BigDecimal requestedQty,
            BigDecimal remainingQty) {
    }

    private final String poNo;
    private final List<LineViolation> lines;

    OverReceiptException(String poNo, List<LineViolation> lines) {
        super("Received quantity exceeds the remaining quantity on purchase order " + poNo);
        this.poNo = poNo;
        this.lines = lines;
    }

    String getPoNo() {
        return poNo;
    }

    List<LineViolation> getLines() {
        return lines;
    }
}