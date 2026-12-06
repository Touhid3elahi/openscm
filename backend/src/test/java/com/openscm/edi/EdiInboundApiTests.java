package com.openscm.edi;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Not @Transactional: the expected receipt, PROCESSED status and audit rows come from async after-commit listeners. */
@SpringBootTest
@AutoConfigureMockMvc
class EdiInboundApiTests {

    private static final String DEMO_USER_HEADER = "X-Demo-User";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EdiInboundService inboundService;

    @Autowired
    PlatformTransactionManager transactionManager;

    @AfterEach
    void cleanup() {
        jdbc.execute("DELETE FROM expected_receipt_line");
        jdbc.execute("DELETE FROM expected_receipt");
        jdbc.execute("DELETE FROM edi_message WHERE direction = 'IN' OR transaction_set = '997'");
    }

    @Test
    void asnBecomesExpectedReceiptAndGoodsReceiptConfirmsIt() throws Exception {
        String poNo = createApprovedPo(20, 8);

        mockMvc.perform(post("/api/edi/inbound")
                        .header(DEMO_USER_HEADER, "buyer1")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(asn(poNo, "SHIP-A1", "10", "4")))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("RECEIVED"))
                .andExpect(jsonPath("$.shipmentId").value("SHIP-A1"))
                .andExpect(jsonPath("$.lineCount").value(2));

        await().atMost(Duration.ofSeconds(15)).until(() -> count(
                "SELECT COUNT(*) FROM edi_message WHERE direction = 'IN' AND po_no = ? AND status = 'PROCESSED'", poNo) == 1);
        Map<String, Object> expected = jdbc.queryForMap(
                "SELECT id, status, shipment_id FROM expected_receipt WHERE po_no = ?", poNo);
        assertEquals("EXPECTED", expected.get("STATUS"));
        assertEquals("SHIP-A1", expected.get("SHIPMENT_ID"));
        long expectedId = ((Number) expected.get("ID")).longValue();

        mockMvc.perform(get("/api/receiving/expected-receipts").param("poNo", poNo).param("status", "EXPECTED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(expectedId))
                .andExpect(jsonPath("$[0].lines.length()").value(2))
                .andExpect(jsonPath("$[0].lines[0].status").value("OK"))
                .andExpect(jsonPath("$[0].lines[0].poLineNo").value(1))
                .andExpect(jsonPath("$[0].lines[0].shippedQty").value(10));

        mockMvc.perform(post("/api/receiving/receipts")
                        .header(DEMO_USER_HEADER, "buyer1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(receiptBody(poNo, expectedId)))
                .andExpect(status().isCreated());

        Map<String, Object> confirmed = jdbc.queryForMap(
                "SELECT status, gr_no, confirmed_by FROM expected_receipt WHERE id = ?", expectedId);
        assertEquals("CONFIRMED", confirmed.get("STATUS"));
        assertEquals("buyer1", confirmed.get("CONFIRMED_BY"));

        // Confirming twice is a state conflict, and the second receipt is not posted.
        mockMvc.perform(post("/api/receiving/receipts")
                        .header(DEMO_USER_HEADER, "buyer1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(receiptBody(poNo, expectedId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EXPECTED_RECEIPT_STATE"));

        await().atMost(Duration.ofSeconds(15)).until(() -> count(
                "SELECT COUNT(*) FROM audit_log WHERE entity_type = 'EDI_MESSAGE' AND entity_key = ? "
                        + "AND event_type IN ('AsnReceived', 'AsnProcessed')",
                String.valueOf(jdbc.queryForObject("SELECT id FROM edi_message WHERE direction = 'IN' AND po_no = ?", Long.class, poNo))) == 2);
    }

    @Test
    void linesBeyondRemainingQuantityBecomeExceptionsWithoutFailingTheFile() throws Exception {
        String poNo = createApprovedPo(5, 4);

        mockMvc.perform(post("/api/edi/inbound")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(asn(poNo, "SHIP-B1", "10", "4")))
                .andExpect(status().isAccepted());

        await().atMost(Duration.ofSeconds(15)).until(() -> count(
                "SELECT COUNT(*) FROM edi_message WHERE direction = 'IN' AND po_no = ? AND status = 'PROCESSED'", poNo) == 1);
        mockMvc.perform(get("/api/receiving/expected-receipts").param("poNo", poNo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].lines[0].status").value("EXCEPTION"))
                .andExpect(jsonPath("$[0].lines[0].exceptionCode").value("QTY_EXCEEDS_REMAINING"))
                .andExpect(jsonPath("$[0].lines[1].status").value("OK"));
    }

    @Test
    void unknownPoIsStoredAsFailedWithReason() throws Exception {
        mockMvc.perform(post("/api/edi/inbound")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(asn("PO-DOES-NOT-EXIST", "SHIP-C1", "1", "1")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("EDI_INVALID"))
                .andExpect(jsonPath("$.errors[0]").value("Unknown purchase order: PO-DOES-NOT-EXIST"));

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT status, direction, error_text FROM edi_message WHERE direction = 'IN' AND po_no = 'PO-DOES-NOT-EXIST'");
        assertEquals("FAILED", row.get("STATUS"));
        assertEquals("IN", row.get("DIRECTION"));
        assertEquals("Unknown purchase order: PO-DOES-NOT-EXIST", String.valueOf(row.get("ERROR_TEXT")));
    }

    @Test
    void wrongSeCountIsRejectedAndStoredAsFailed() throws Exception {
        String poNo = createApprovedPo(10, 4);

        mockMvc.perform(post("/api/edi/inbound")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(asn(poNo, "SHIP-D1", "10", "4").replace("SE*15*", "SE*9*")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("EDI_INVALID"))
                .andExpect(jsonPath("$.messageId").isNumber())
                .andExpect(jsonPath("$.errors[0]").value(org.hamcrest.Matchers.containsString("SE01")));

        assertEquals("FAILED", jdbc.queryForObject(
                "SELECT status FROM edi_message WHERE direction = 'IN' AND po_no = ?", String.class, poNo));
        assertEquals(0, count("SELECT COUNT(*) FROM expected_receipt WHERE po_no = ?", poNo));
    }

    @Test
    void duplicateShipmentIsAConflictAndMultipartIsAccepted() throws Exception {
        String poNo = createApprovedPo(10, 4);
        MockMultipartFile file = new MockMultipartFile(
                "file", "asn.x12", "text/plain", asn(poNo, "SHIP-E1", "1", "1").getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/edi/inbound").file(file))
                .andExpect(status().isAccepted());
        mockMvc.perform(post("/api/edi/inbound")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(asn(poNo, "SHIP-E1", "1", "1")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EDI_CONFLICT"));
        mockMvc.perform(post("/api/edi/inbound").contentType(MediaType.TEXT_PLAIN).content("   "))
                .andExpect(status().isBadRequest());
    }

    @Test
    void concurrentIdenticalUploadsYieldOneAcceptedAndOneConflict() throws Exception {
        String poNo = createApprovedPo(10, 4);
        String payload = asn(poNo, "SHIP-R1", "1", "1");
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        CountDownLatch start = new CountDownLatch(1);

        Callable<EdiInboundService.Result> task = () -> {
            // The dev-profile current-user provider reads the X-Demo-User header from the bound request.
            MockHttpServletRequest request = new MockHttpServletRequest();
            request.addHeader(DEMO_USER_HEADER, "buyer1");
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
            try {
                start.await();
                return tx.execute(status -> {
                    EdiInboundService.Result result = inboundService.receive856(payload);
                    // Hold the transaction open so an unserialized competitor would pass the duplicate check too.
                    try {
                        Thread.sleep(500);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    return result;
                });
            } finally {
                RequestContextHolder.resetRequestAttributes();
            }
        };

        ExecutorService executor = Executors.newFixedThreadPool(2);
        List<EdiInboundService.Outcome> outcomes = new ArrayList<>();
        try {
            List<Future<EdiInboundService.Result>> futures = List.of(executor.submit(task), executor.submit(task));
            start.countDown();
            for (Future<EdiInboundService.Result> future : futures) {
                outcomes.add(future.get(20, TimeUnit.SECONDS).outcome());
            }
        } finally {
            executor.shutdownNow();
        }

        assertEquals(1, outcomes.stream().filter(o -> o == EdiInboundService.Outcome.ACCEPTED).count());
        assertEquals(1, outcomes.stream().filter(o -> o == EdiInboundService.Outcome.CONFLICT).count());
        assertEquals(1, count("SELECT COUNT(*) FROM edi_message WHERE direction = 'IN' AND po_no = ? "
                + "AND status IN ('RECEIVED', 'PROCESSED')", poNo));
        assertEquals(1, count("SELECT COUNT(*) FROM edi_message WHERE direction = 'IN' AND po_no = ? "
                + "AND status = 'FAILED'", poNo));
        // Let the async listener finish before cleanup; exactly one expected receipt results.
        await().atMost(Duration.ofSeconds(15)).until(() -> count(
                "SELECT COUNT(*) FROM edi_message WHERE direction = 'IN' AND po_no = ? AND status = 'PROCESSED'", poNo) == 1);
        assertEquals(1, count("SELECT COUNT(*) FROM expected_receipt WHERE po_no = ?", poNo));
    }

    @Test
    void messageDetailShowsParsedViewAndErrors() throws Exception {
        String poNo = createApprovedPo(10, 4);
        mockMvc.perform(post("/api/edi/inbound")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(asn(poNo, "SHIP-F1", "10", "4")))
                .andExpect(status().isAccepted());
        long id = jdbc.queryForObject("SELECT id FROM edi_message WHERE direction = 'IN' AND po_no = ?", Long.class, poNo);

        mockMvc.perform(get("/api/edi/messages/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message.direction").value("IN"))
                .andExpect(jsonPath("$.parsed.shipmentId").value("SHIP-F1"))
                .andExpect(jsonPath("$.parsed.lines.length()").value(2))
                .andExpect(jsonPath("$.errors.length()").value(0));
        mockMvc.perform(get("/api/edi/messages/" + Long.MAX_VALUE)).andExpect(status().isNotFound());
    }

    private long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }

    private static String asn(String poNo, String shipmentId, String qty1, String qty2) throws Exception {
        return X12AsnReaderTests.golden()
                .replace("PO000123", poNo)
                .replace("SHIP-0001", shipmentId)
                .replace("SN1*1*10*PC", "SN1*1*" + qty1 + "*PC")
                .replace("SN1*2*4*BX", "SN1*2*" + qty2 + "*BX");
    }

    private static String receiptBody(String poNo, long expectedReceiptId) {
        return """
                {"poNo":"%s","receivedDate":"2026-11-21","expectedReceiptId":%d,
                 "lines":[{"poLineNo":1,"receivedQty":10},{"poLineNo":2,"receivedQty":4}]}
                """.formatted(poNo, expectedReceiptId);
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
