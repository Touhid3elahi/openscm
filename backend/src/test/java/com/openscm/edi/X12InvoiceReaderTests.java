package com.openscm.edi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

class X12InvoiceReaderTests {

    private final X12InvoiceReader reader = new X12InvoiceReader();

    static String golden() throws Exception {
        return new ClassPathResource("edi/810-golden.x12").getContentAsString(StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    @Test
    void parsesGoldenFile() throws Exception {
        X12InvoiceReader.Result result = reader.read(golden());

        assertTrue(result.ok(), () -> "unexpected errors: " + result.errors());
        X12InvoiceReader.Invoice invoice = result.invoice();
        assertEquals("000000021", invoice.interchangeControl());
        assertEquals("INV-0001", invoice.invoiceNo());
        assertEquals(LocalDate.of(2026, 11, 25), invoice.invoiceDate());
        assertEquals("PO000123", invoice.poNo());
        assertEquals("SUP001", invoice.supplierCode());
        assertEquals("JPY", invoice.currency());
        assertEquals(0, new BigDecimal("2002").compareTo(invoice.totalAmount()));
        assertEquals(2, invoice.lines().size());
        X12InvoiceReader.Line first = invoice.lines().get(0);
        assertEquals(1, first.poLineNo());
        assertEquals(new BigDecimal("10"), first.quantity());
        assertEquals("PC", first.unitOfMeasure());
        assertEquals(new BigDecimal("100"), first.unitPrice());
        assertEquals("ITM001", first.buyerPart());
        assertEquals(new BigDecimal("250.5"), invoice.lines().get(1).unitPrice());
    }

    @Test
    void totalMustEqualSumOfLinesAtCurrencyScale() throws Exception {
        // JPY has no minor unit: 4 x 250.5 = 1002 and 10 x 100 = 1000, so 2002.00 is the only valid TDS.
        var errors = reader.read(golden().replace("TDS*200200", "TDS*200250")).errors();
        assertEquals(1, errors.size(), () -> "errors: " + errors);
        assertTrue(errors.get(0).contains("TDS01 total 2002.50") && errors.get(0).contains("2002 JPY"));

        // USD keeps cents: 4 x 250.555 = 1002.22 (half-up per line), total 2002.22.
        String usd = golden().replace("CUR*SE*JPY", "CUR*SE*USD").replace("250.5*", "250.555*");
        assertTrue(reader.read(usd.replace("TDS*200200", "TDS*200222")).ok());
        assertTrue(reader.read(usd.replace("TDS*200200", "TDS*200200")).errors().stream()
                .anyMatch(e -> e.contains("TDS01")));
    }

    @Test
    void withoutCurTheTotalIsCheckedByTheCallerWithThePoCurrency() throws Exception {
        String noCur = golden().replace("CUR*SE*JPY~\n", "").replace("SE*11*", "SE*10*")
                .replace("TDS*200200", "TDS*1");
        X12InvoiceReader.Result result = reader.read(noCur);

        assertTrue(result.ok(), () -> "errors: " + result.errors());
        assertNull(result.invoice().currency());
        assertEquals(1, X12InvoiceReader.checkTotal(result.invoice(), "JPY").size());
        assertEquals(List.of(), X12InvoiceReader.checkTotal(
                reader.read(noCur.replace("TDS*1~", "TDS*200200~")).invoice(), "JPY"));
    }

    @Test
    void rejectsWrongSeCountAndControlNumbers() throws Exception {
        String broken = golden().replace("SE*11*", "SE*12*").replace("GE*1*000000021", "GE*1*000000099");
        var errors = reader.read(broken).errors();

        assertTrue(errors.stream().anyMatch(e -> e.contains("SE01") && e.contains("11 segments")), () -> "errors: " + errors);
        assertTrue(errors.stream().anyMatch(e -> e.contains("GS06")), () -> "errors: " + errors);
    }

    @Test
    void reportsMissingHeaderDataAndBadLines() throws Exception {
        String broken = golden()
                .replace("BIG*261125*INV-0001**PO000123", "BIG*261199*")
                .replace("N1*SE*Kansai Precision Parts Co.*92*SUP001", "N1*SE*Kansai Precision Parts Co.")
                .replace("IT1*2*4*BX*250.5*", "IT1*1*0*BX*abc*")
                .replace("CTT*2", "CTT*3");
        var errors = reader.read(broken).errors();

        assertTrue(errors.stream().anyMatch(e -> e.contains("BIG01")), () -> "errors: " + errors);
        assertTrue(errors.stream().anyMatch(e -> e.contains("BIG02")), () -> "errors: " + errors);
        assertTrue(errors.stream().anyMatch(e -> e.contains("BIG04")), () -> "errors: " + errors);
        assertTrue(errors.stream().anyMatch(e -> e.contains("N104")), () -> "errors: " + errors);
        assertTrue(errors.stream().anyMatch(e -> e.contains("duplicate PO line 1")), () -> "errors: " + errors);
        assertTrue(errors.stream().anyMatch(e -> e.contains("IT102")), () -> "errors: " + errors);
        assertTrue(errors.stream().anyMatch(e -> e.contains("IT104")), () -> "errors: " + errors);
        assertTrue(errors.stream().anyMatch(e -> e.contains("CTT01 is 3")), () -> "errors: " + errors);
    }

    @Test
    void rejectsSecondPurchaseOrderAndWrongTransactionSet() throws Exception {
        var errors = reader.read(golden().replace("*PO*PO000123~", "*PO*PO000999~")).errors();
        assertTrue(errors.stream().anyMatch(e -> e.contains("PO000999")), () -> "errors: " + errors);

        var wrongSet = reader.read(golden().replace("ST*810*", "ST*856*").replace("GS*IN*", "GS*SH*")).errors();
        assertTrue(wrongSet.contains("ST01 must be 810 but is '856'"), () -> "errors: " + wrongSet);
        assertTrue(wrongSet.contains("GS01 functional identifier must be IN but is 'SH'"), () -> "errors: " + wrongSet);
        assertEquals(List.of("File does not start with a complete ISA segment (expected 106 characters)"),
                reader.read("garbage").errors());
    }

    @Test
    void routingReadsTheTransactionSetId() throws Exception {
        assertEquals("810", X12Envelope.transactionSetId(golden()));
        assertEquals("856", X12Envelope.transactionSetId(X12AsnReaderTests.golden()));
        assertNull(X12Envelope.transactionSetId("not x12"));
    }
}
