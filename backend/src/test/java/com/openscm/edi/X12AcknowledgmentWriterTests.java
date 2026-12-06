package com.openscm.edi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

class X12AcknowledgmentWriterTests {

    private final X12AcknowledgmentWriter writer = new X12AcknowledgmentWriter();
    private static final X12PurchaseOrderWriter.Interchange INTERCHANGE = new X12PurchaseOrderWriter.Interchange(
            "OPENSCM", "SUPPLIER", 42, LocalDateTime.of(2026, 11, 20, 10, 30));

    static String golden() throws Exception {
        return new ClassPathResource("edi/997-golden.x12").getContentAsString(StandardCharsets.UTF_8)
                .replace("\r\n", "\n");
    }

    @Test
    void acceptedAsnMatchesGoldenFile() throws Exception {
        String actual = writer.write(INTERCHANGE, new X12AcknowledgmentWriter.Acknowledged(
                "SH", "000000007", "856", "000000007", X12AcknowledgmentWriter.Code.A));

        assertEquals(golden(), actual);
        assertEquals(106, actual.indexOf('~') + 1, "ISA segment must be 106 characters");
        assertEquals(X12AcknowledgmentWriter.Code.A, X12AcknowledgmentWriter.codeOf(actual));
    }

    @Test
    void rejectedAndAcceptedWithErrorsSetAk5AndAk9() {
        String rejected = writer.write(INTERCHANGE, new X12AcknowledgmentWriter.Acknowledged(
                "IN", "000000021", "810", "0021", X12AcknowledgmentWriter.Code.R));
        assertTrue(rejected.contains("AK1*IN*000000021~\nAK2*810*0021~\nAK5*R~\nAK9*R*1*1*0~\n"), rejected);

        String withErrors = writer.write(INTERCHANGE, new X12AcknowledgmentWriter.Acknowledged(
                "SH", "000000007", "856", "000000007", X12AcknowledgmentWriter.Code.E));
        assertTrue(withErrors.contains("AK5*E~\nAK9*E*1*1*1~\nSE*6*000000042~\n"), withErrors);
        assertEquals(X12AcknowledgmentWriter.Code.E, X12AcknowledgmentWriter.codeOf(withErrors));
    }

    @Test
    void codeOfIgnoresTextWithoutAk5() {
        assertNull(X12AcknowledgmentWriter.codeOf(null));
        assertNull(X12AcknowledgmentWriter.codeOf("ISA*00~"));
    }
}
