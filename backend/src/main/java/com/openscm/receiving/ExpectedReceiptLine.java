package com.openscm.receiving;

import java.math.BigDecimal;

/**
 * One ASN line. {@code status} is OK (can be pre-filled into the goods receipt) or EXCEPTION, with a code
 * such as QTY_EXCEEDS_REMAINING, UNKNOWN_LINE, ITEM_MISMATCH or AMBIGUOUS_ITEM.
 */
public record ExpectedReceiptLine(
        Long id,
        Long expectedReceiptId,
        int asnLineNo,
        Integer poLineNo,
        String itemCode,
        BigDecimal shippedQty,
        String status,
        String exceptionCode,
        String exceptionDetail) {
}
