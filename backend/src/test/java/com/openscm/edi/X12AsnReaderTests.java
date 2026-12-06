package com.openscm.edi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

class X12AsnReaderTests {

    private final X12AsnReader reader = new X12AsnReader();

    static String golden() throws Exception {
        return new ClassPathResource("edi/856-golden.x12").getContentAsString(StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    @Test
    void parsesGoldenFile() throws Exception {
        X12AsnReader.Result result = reader.read(golden());

        assertTrue(result.ok(), () -> "unexpected errors: " + result.errors());
        X12AsnReader.Asn asn = result.asn();
        assertEquals("000000007", asn.interchangeControl());
        assertEquals("SHIP-0001", asn.shipmentId());
        assertEquals(LocalDate.of(2026, 11, 20), asn.shipDate());
        assertEquals("PO000123", asn.poNo());
        assertEquals(2, asn.lines().size());
        assertEquals(1, asn.lines().get(0).poLineNo());
        assertEquals("ITM001", asn.lines().get(0).itemCode());
        assertEquals(new BigDecimal("10"), asn.lines().get(0).shippedQty());
        assertEquals(2, asn.lines().get(1).poLineNo());
        assertEquals("ITM003", asn.lines().get(1).itemCode());
        assertEquals(new BigDecimal("4"), asn.lines().get(1).shippedQty());
    }

    @Test
    void parsesWindowsLineEndings() throws Exception {
        assertTrue(reader.read(golden().replace("\n", "\r\n")).ok());
    }

    @Test
    void rejectsWrongSeSegmentCount() throws Exception {
        X12AsnReader.Result result = reader.read(golden().replace("SE*15*", "SE*14*"));

        assertTrue(result.errors().stream().anyMatch(e -> e.contains("SE01") && e.contains("15 segments")),
                () -> "errors: " + result.errors());
    }

    @Test
    void rejectsMismatchedControlNumbers() throws Exception {
        String broken = golden()
                .replace("ST*856*000000007", "ST*856*000000008")
                .replace("GE*1*000000007", "GE*1*000000009")
                .replace("IEA*1*000000007", "IEA*1*000000010");

        var errors = reader.read(broken).errors();

        assertTrue(errors.stream().anyMatch(e -> e.contains("ST02")), errors::toString);
        assertTrue(errors.stream().anyMatch(e -> e.contains("GS06")), errors::toString);
        assertTrue(errors.stream().anyMatch(e -> e.contains("ISA13")), errors::toString);
    }

    @Test
    void reportsAllProblemsAtOnce() throws Exception {
        String broken = golden()
                .replace("PRF*PO000123~\n", "")
                .replace("SN1*1*10*PC", "SN1*1*abc*PC")
                .replace("SE*15*", "SE*3*");

        var errors = reader.read(broken).errors();

        assertTrue(errors.size() >= 3, errors::toString);
        assertTrue(errors.stream().anyMatch(e -> e.contains("PRF")), errors::toString);
        assertTrue(errors.stream().anyMatch(e -> e.contains("SN102")), errors::toString);
        assertTrue(errors.stream().anyMatch(e -> e.contains("SE01")), errors::toString);
    }

    @Test
    void rejectsGarbageAndWrongTransactionSet() throws Exception {
        assertTrue(reader.read("hello").errors().get(0).contains("ISA"));
        assertTrue(reader.read("").errors().get(0).contains("ISA"));
        var errors = reader.read(golden().replace("ST*856*", "ST*850*")).errors();
        assertTrue(errors.stream().anyMatch(e -> e.contains("ST01")), errors::toString);
    }

    @Test
    void rejectsDuplicateLinesAndNonPositiveQuantity() throws Exception {
        String dup = golden().replace("LIN*2*BP*ITM003~\nSN1*2*4*BX~", "LIN*1*BP*ITM001~\nSN1*1*0*BX~");

        var errors = reader.read(dup).errors();

        assertTrue(errors.stream().anyMatch(e -> e.contains("greater than zero")), errors::toString);
    }

    @Test
    void keepsHeaderFieldsWhenOnlyEnvelopeIsWrong() throws Exception {
        X12AsnReader.Result result = reader.read(golden().replace("SE*15*", "SE*14*"));

        assertEquals("SHIP-0001", result.asn().shipmentId());
        assertEquals("PO000123", result.asn().poNo());
    }
}
