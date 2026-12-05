package com.openscm.edi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import com.openscm.edi.X12PurchaseOrderWriter.Interchange;
import com.openscm.edi.X12PurchaseOrderWriter.Line;
import com.openscm.edi.X12PurchaseOrderWriter.Order;
import com.openscm.edi.X12PurchaseOrderWriter.Party;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

class X12PurchaseOrderWriterTests {

    private final X12PurchaseOrderWriter writer = new X12PurchaseOrderWriter();

    @Test
    void matchesGoldenFile() throws Exception {
        String expected = new ClassPathResource("edi/850-golden.x12")
                .getContentAsString(StandardCharsets.UTF_8)
                .replace("\r\n", "\n");

        assertEquals(expected, writer.write(interchange(1), order("Urgent: palletised")));
    }

    @Test
    void seCountsSegmentsFromStThroughSeInclusive() {
        List<String> segments = segments(writer.write(interchange(1), order("Urgent: palletised")));

        int start = indexOfPrefix(segments, "ST*");
        int end = indexOfPrefix(segments, "SE*");

        assertEquals(end - start + 1, Integer.parseInt(element(segments.get(end), 1)));
    }

    @Test
    void controlNumbersMatchAcrossIsaGsStAndTrailers() {
        List<String> segments = segments(writer.write(interchange(42), order(null)));

        String control = element(find(segments, "ISA*"), 13);
        assertEquals("000000042", control);
        assertEquals(control, element(find(segments, "IEA*"), 2));
        assertEquals(control, element(find(segments, "GS*"), 6));
        assertEquals(control, element(find(segments, "GE*"), 2));
        assertEquals(control, element(find(segments, "ST*"), 2));
        assertEquals(control, element(find(segments, "SE*"), 2));

        assertEquals("1", element(find(segments, "GE*"), 1));
        assertEquals("1", element(find(segments, "IEA*"), 1));
        assertEquals("2", element(find(segments, "CTT*"), 1));
    }

    @Test
    void isaIsFixedWidthAndEverySegmentIsTerminated() {
        String payload = writer.write(interchange(1), order(null));
        String isa = payload.lines().findFirst().orElseThrow();

        assertEquals(105, isa.length() - 1);
        assertEquals(true, payload.endsWith("IEA*1*000000001~\n"));
    }

    @Test
    void delimitersInsideValuesAreReplacedSoSegmentStructureHolds() {
        List<String> segments = segments(writer.write(interchange(1), order("a*b~c")));

        assertEquals("REF*ZZ*a b c", find(segments, "REF*"));
        assertEquals(11, Integer.parseInt(element(find(segments, "SE*"), 1)));
    }

    private static Interchange interchange(long controlNumber) {
        return new Interchange("OPENSCM", "SUPPLIER", controlNumber, LocalDateTime.of(2026, 11, 18, 9, 30));
    }

    private static Order order(String remarks) {
        return new Order(
                "PO000123",
                LocalDate.of(2026, 11, 18),
                LocalDate.of(2026, 12, 1),
                remarks,
                new Party("OpenSCM Buyer", "OPENSCM"),
                new Party("Acme Fasteners", "SUP001"),
                new Party("Main Plant", "PLT001"),
                List.of(
                        new Line(1, "ITM001", new BigDecimal("10"), "PCS", new BigDecimal("2.50")),
                        new Line(2, "ITM003", new BigDecimal("4.0000"), "BOX", new BigDecimal("100.00"))));
    }

    private static List<String> segments(String payload) {
        return Arrays.stream(payload.split("~"))
                .map(String::strip)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    private static String find(List<String> segments, String prefix) {
        return segments.get(indexOfPrefix(segments, prefix));
    }

    private static int indexOfPrefix(List<String> segments, String prefix) {
        for (int i = 0; i < segments.size(); i++) {
            if (segments.get(i).startsWith(prefix)) {
                return i;
            }
        }
        throw new IllegalArgumentException("No segment starting with " + prefix);
    }

    /** Element by position where index 0 is the segment id (e.g. ISA13 is index 13). */
    private static String element(String segment, int index) {
        return segment.split("\\*", -1)[index];
    }
}
