package com.openscm.edi;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** One EDI message with its parse errors and (inbound 856 only) the parsed view of the stored file. */
public record EdiMessageDetail(EdiMessage message, List<String> errors, ParsedAsn parsed) {

    public record ParsedAsn(String shipmentId, LocalDate shipDate, String poNo, List<ParsedLine> lines) {
    }

    public record ParsedLine(int position, Integer poLineNo, String itemCode, BigDecimal shippedQty) {
    }
}
