package com.openscm.shipping;

import java.math.BigDecimal;
import java.util.List;

/** Packed quantity exceeds what is left to ship on one or more PO lines: 422 OVER_SHIPMENT. */
class OverShipmentException extends RuntimeException {

    static final String CODE = "OVER_SHIPMENT";

    record LineViolation(
            int poLineNo,
            String itemCode,
            BigDecimal orderedQty,
            BigDecimal receivedQty,
            BigDecimal inTransitQty,
            BigDecimal remainingQty,
            BigDecimal requestedQty) {
    }

    private final String poNo;
    private final List<LineViolation> lines;

    OverShipmentException(String poNo, List<LineViolation> lines) {
        super("Packed quantity exceeds the quantity left to ship on purchase order " + poNo);
        this.poNo = poNo;
        this.lines = List.copyOf(lines);
    }

    String getPoNo() {
        return poNo;
    }

    List<LineViolation> getLines() {
        return lines;
    }
}
