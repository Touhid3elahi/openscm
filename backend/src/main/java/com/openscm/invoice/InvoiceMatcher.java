package com.openscm.invoice;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.openscm.purchasing.PurchaseOrderSnapshot;

/** Pure 3-way match rules: PO x goods receipts x invoice. */
final class InvoiceMatcher {

    private InvoiceMatcher() {
    }

    /**
     * @param invoiced cumulative invoiced quantity per PO line, including the invoice being matched
     * @param priceTolerance allowed relative deviation of the invoice unit price from the PO unit price
     */
    static MatchResult evaluate(
            PurchaseOrderSnapshot po,
            Invoice invoice,
            List<InvoiceLine> lines,
            Map<Integer, BigDecimal> received,
            Map<Integer, BigDecimal> invoiced,
            BigDecimal priceTolerance) {
        Map<Integer, PurchaseOrderSnapshot.Line> poLines = new HashMap<>();
        po.lines().forEach(l -> poLines.put(l.lineNo(), l));

        boolean supplierMismatch = !po.supplierCode().equals(invoice.supplierCode());
        boolean currencyMismatch = !po.currency().equalsIgnoreCase(invoice.currency());

        boolean matched = true;
        List<MatchResult.Line> result = new ArrayList<>();
        for (InvoiceLine line : lines) {
            PurchaseOrderSnapshot.Line poLine = poLines.get(line.poLineNo());
            BigDecimal receivedQty = received.getOrDefault(line.poLineNo(), BigDecimal.ZERO);
            BigDecimal invoicedQty = invoiced.getOrDefault(line.poLineNo(), BigDecimal.ZERO);

            List<MatchReason> reasons = new ArrayList<>();
            if (invoicedQty.compareTo(receivedQty) > 0) {
                reasons.add(MatchReason.QTY_EXCEEDS_RECEIVED);
            }
            BigDecimal allowedDeviation = poLine.unitPrice().multiply(priceTolerance);
            if (line.unitPrice().subtract(poLine.unitPrice()).abs().compareTo(allowedDeviation) > 0) {
                reasons.add(MatchReason.PRICE_VARIANCE);
            }
            if (supplierMismatch) {
                reasons.add(MatchReason.SUPPLIER_MISMATCH);
            }
            if (currencyMismatch) {
                reasons.add(MatchReason.CURRENCY_MISMATCH);
            }
            matched &= reasons.isEmpty();
            result.add(new MatchResult.Line(
                    line.poLineNo(),
                    poLine.itemCode(),
                    poLine.orderedQty(),
                    receivedQty,
                    invoicedQty,
                    poLine.unitPrice(),
                    line.unitPrice(),
                    List.copyOf(reasons)));
        }
        return new MatchResult(matched, result);
    }
}
