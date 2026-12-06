package com.openscm.edi;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openscm.events.AsnProcessed;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Outbound 997 for inbound 856/810. Not @Transactional: the 997 is written by the async after-commit edi listener. */
@SpringBootTest
@AutoConfigureMockMvc
class EdiAcknowledgmentApiTests {

    private static final String DEMO_USER_HEADER = "X-Demo-User";
    private static final Duration WAIT = Duration.ofSeconds(15);

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EdiAcknowledgmentService acknowledgments;

    @Autowired
    ApplicationEventPublisher eventPublisher;

    @Autowired
    PlatformTransactionManager transactionManager;

    @AfterEach
    void cleanup() {
        jdbc.execute("DELETE FROM supplier_invoice_line");
        jdbc.execute("DELETE FROM supplier_invoice");
        jdbc.execute("DELETE FROM expected_receipt_line");
        jdbc.execute("DELETE FROM expected_receipt");
        jdbc.execute("DELETE FROM edi_message WHERE direction = 'IN' OR transaction_set = '997'");
    }

    @Test
    void acceptedAsnGetsGolden997AndDetailShowsIt() throws Exception {
        String poNo = createApprovedPo(20, 8);
        long inboundId = upload(asn(poNo, "SHIP-K1", "10", "4"), 202);

        Map<String, Object> ack = awaitAck(inboundId);
        assertEquals("OUT", ack.get("DIRECTION"));
        assertEquals("GENERATED", ack.get("STATUS"));
        assertEquals(poNo, ack.get("PO_NO"));
        String control = (String) ack.get("CONTROL_NUMBER");
        assertEquals(X12AcknowledgmentWriterTests.golden(), normalize(payload(ack), control));
        assertEquals("PROCESSED", jdbc.queryForObject(
                "SELECT status FROM edi_message WHERE id = ?", String.class, inboundId));

        long ackId = ((Number) ack.get("ID")).longValue();
        mockMvc.perform(get("/api/edi/messages/" + inboundId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acknowledgment.id").value(ackId))
                .andExpect(jsonPath("$.acknowledgment.code").value("A"))
                .andExpect(jsonPath("$.acknowledgment.controlNumber").value(control));
        mockMvc.perform(get("/api/edi/messages/" + ackId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message.transactionSet").value("997"))
                .andExpect(jsonPath("$.message.relatedMessageId").value(inboundId))
                .andExpect(jsonPath("$.acknowledgment").isEmpty());
        mockMvc.perform(get("/api/edi/messages/" + ackId + "/raw"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Content-Disposition", org.hamcrest.Matchers.containsString("997-" + poNo)));
    }

    @Test
    void partiallyExceptionalAsnIsAcknowledgedWithErrors() throws Exception {
        String poNo = createApprovedPo(5, 4);
        long inboundId = upload(asn(poNo, "SHIP-K2", "10", "4"), 202);

        String x12 = payload(awaitAck(inboundId));
        assertTrue(x12.contains("AK2*856*000000007~\nAK5*E~\nAK9*E*1*1*1~"), x12);
    }

    @Test
    void rejected810IsAcknowledgedAsRejected() throws Exception {
        String poNo = createApprovedPo(10, 4);
        // The PO is only APPROVED (nothing received): the 810 is a 409 conflict and stored as FAILED.
        long inboundId = upload(EdiInvoiceInboundApiTests.invoice810(poNo, "INV-K3", "100", "100"), 409);

        String x12 = payload(awaitAck(inboundId));
        assertTrue(x12.contains("GS*FA*OPENSCM*SUPPLIER*"), x12);
        assertTrue(x12.contains("AK1*IN*"), x12);
        assertTrue(x12.contains("AK2*810*"), x12);
        assertTrue(x12.contains("AK5*R~\nAK9*R*1*1*0~"), x12);
    }

    @Test
    void unparseableEnvelopeGetsNo997() throws Exception {
        long inboundId = upload("this is not an X12 interchange", 422);

        assertEquals("FAILED", jdbc.queryForObject(
                "SELECT status FROM edi_message WHERE id = ?", String.class, inboundId));
        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(5))
                .until(() -> ackCount(inboundId) == 0);
    }

    @Test
    void redeliveredEventAndConcurrentCallsKeepExactlyOne997() throws Exception {
        String poNo = createApprovedPo(20, 8);
        long inboundId = upload(asn(poNo, "SHIP-K4", "10", "4"), 202);
        long firstAckId = ((Number) awaitAck(inboundId).get("ID")).longValue();

        // Re-delivered event (as after a restart with an incomplete publication): no second 997.
        new TransactionTemplate(transactionManager).executeWithoutResult(s -> eventPublisher.publishEvent(
                new AsnProcessed(inboundId, 0L, poNo, "SHIP-K4", 0, "buyer1", Instant.now())));
        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(5)).until(() -> ackCount(inboundId) == 1);
        assertEquals(firstAckId, jdbc.queryForObject(
                "SELECT id FROM edi_message WHERE related_message_id = ?", Long.class, inboundId));

        // Two concurrent deliveries for a message without a 997: the unique constraint lets exactly one through.
        jdbc.update("DELETE FROM edi_message WHERE related_message_id = ?", inboundId);
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Boolean> task = () -> {
            start.await();
            return tx.execute(s -> {
                boolean stored = acknowledgments.acknowledge(inboundId, X12AcknowledgmentWriter.Code.A);
                try {
                    Thread.sleep(300);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return stored;
            });
        };
        ExecutorService executor = Executors.newFixedThreadPool(2);
        List<Boolean> results = new ArrayList<>();
        try {
            List<Future<Boolean>> futures = List.of(executor.submit(task), executor.submit(task));
            start.countDown();
            for (Future<Boolean> future : futures) {
                results.add(future.get(20, TimeUnit.SECONDS));
            }
        } finally {
            executor.shutdownNow();
        }
        assertEquals(1, results.stream().filter(Boolean::booleanValue).count());
        assertEquals(1, ackCount(inboundId));
    }

    private Map<String, Object> awaitAck(long inboundId) {
        await().atMost(WAIT).until(() -> ackCount(inboundId) == 1);
        return jdbc.queryForMap("SELECT id, direction, status, po_no, control_number, payload FROM edi_message "
                + "WHERE related_message_id = ? AND transaction_set = '997'", inboundId);
    }

    private long ackCount(long inboundId) {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM edi_message WHERE related_message_id = ? "
                + "AND transaction_set = '997'", Long.class, inboundId);
        return n == null ? 0 : n;
    }

    private static String payload(Map<String, Object> row) throws Exception {
        Object value = row.get("PAYLOAD");
        if (value instanceof java.sql.Clob clob) {
            return clob.getSubString(1, (int) clob.length());
        }
        return String.valueOf(value);
    }

    /** Replaces the run-dependent date/time and 997 control number (not the AK1/AK2 inbound ones) with the golden values. */
    private static String normalize(String x12, String control) {
        return x12.lines()
                .map(line -> line.startsWith("AK") ? line : line
                        .replaceAll("\\*\\d{6}\\*\\d{4}\\*", "*261120*1030*")
                        .replace(control, "000000042"))
                .collect(Collectors.joining("\n", "", "\n"));
    }

    private long upload(String payload, int expectedStatus) throws Exception {
        String body = mockMvc.perform(post("/api/edi/inbound")
                        .header(DEMO_USER_HEADER, "buyer1")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(payload))
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("messageId").asLong();
    }

    private static String asn(String poNo, String shipmentId, String qty1, String qty2) throws Exception {
        return X12AsnReaderTests.golden()
                .replace("PO000123", poNo)
                .replace("SHIP-0001", shipmentId)
                .replace("SN1*1*10*PC", "SN1*1*" + qty1 + "*PC")
                .replace("SN1*2*4*BX", "SN1*2*" + qty2 + "*BX");
    }

    private String createApprovedPo(int qty1, int qty2) throws Exception {
        String body = """
                {"supplierCode":"SUP001","plantCode":"PLT001","orderDate":"2026-11-18","lines":[
                  {"itemCode":"ITM001","quantity":%d,"unitPrice":100},
                  {"itemCode":"ITM003","quantity":%d,"unitPrice":100}]}
                """.formatted(qty1, qty2);
        String created = mockMvc.perform(post("/api/purchasing/orders")
                        .header(DEMO_USER_HEADER, "buyer1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String poNo = objectMapper.readTree(created).get("poNo").asText();
        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/submit")
                        .header(DEMO_USER_HEADER, "buyer1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"version\": 0 }"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/approve")
                        .header(DEMO_USER_HEADER, "approver1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"version\": 1 }"))
                .andExpect(status().isOk());
        return poNo;
    }
}
