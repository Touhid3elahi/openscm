package com.openscm.edi;

import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.math.RoundingMode;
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

/** Inbound 810. Not @Transactional: the invoice, PROCESSED status and audit rows come from async listeners. */
@SpringBootTest
@AutoConfigureMockMvc
class EdiInvoiceInboundApiTests {

    private static final String DEMO_USER_HEADER = "X-Demo-User";
    private static final Duration WAIT = Duration.ofSeconds(15);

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
        jdbc.execute("DELETE FROM supplier_invoice_line");
        jdbc.execute("DELETE FROM supplier_invoice");
        jdbc.execute("DELETE FROM edi_message WHERE direction = 'IN' OR transaction_set = '997'");
    }

    @Test
    void goldenInvoiceCreatesMatchedEdiInvoice() throws Exception {
        String poNo = createReceivedPo();

        mockMvc.perform(post("/api/edi/inbound")
                        .header(DEMO_USER_HEADER, "buyer1")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(invoice810(poNo, "INV-G1", "100", "100")))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("RECEIVED"))
                .andExpect(jsonPath("$.transactionSet").value("810"))
                .andExpect(jsonPath("$.invoiceNo").value("INV-G1"))
                .andExpect(jsonPath("$.lineCount").value(2));
        long messageId = messageId(poNo);

        await().atMost(WAIT).until(() -> "PROCESSED".equals(messageStatus(messageId)));
        Map<String, Object> invoice = jdbc.queryForMap(
                "SELECT id, status, source, edi_message_id, created_by, total_amount FROM supplier_invoice "
                        + "WHERE po_no = ?", poNo);
        assertEquals("MATCHED", invoice.get("STATUS"));
        assertEquals("EDI", invoice.get("SOURCE"));
        assertEquals(messageId, ((Number) invoice.get("EDI_MESSAGE_ID")).longValue());
        assertEquals("buyer1", invoice.get("CREATED_BY"));
        assertEquals(0, new BigDecimal("1400").compareTo((BigDecimal) invoice.get("TOTAL_AMOUNT")));
        long invoiceId = ((Number) invoice.get("ID")).longValue();

        mockMvc.perform(get("/api/edi/messages/" + messageId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message.transactionSet").value("810"))
                .andExpect(jsonPath("$.message.status").value("PROCESSED"))
                .andExpect(jsonPath("$.message.invoiceId").value(invoiceId))
                .andExpect(jsonPath("$.message.invoiceNo").value("INV-G1"))
                .andExpect(jsonPath("$.message.supplierCode").value("SUP001"))
                .andExpect(jsonPath("$.parsedInvoice.invoiceNo").value("INV-G1"))
                .andExpect(jsonPath("$.parsedInvoice.lines.length()").value(2))
                .andExpect(jsonPath("$.parsedInvoice.lines[0].buyerPart").value("ITM001"))
                .andExpect(jsonPath("$.parsed").doesNotExist());
        mockMvc.perform(get("/api/invoices/" + invoiceId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("EDI"))
                .andExpect(jsonPath("$.ediMessageId").value(messageId));

        await().atMost(WAIT).until(() -> count(
                "SELECT COUNT(*) FROM audit_log WHERE entity_type = 'EDI_MESSAGE' AND entity_key = ? "
                        + "AND event_type IN ('InvoiceReceivedViaEdi', 'EdiInvoiceProcessed')",
                String.valueOf(messageId)) == 2);
        await().atMost(WAIT).until(() -> count(
                "SELECT COUNT(*) FROM audit_log WHERE entity_type = 'INVOICE' AND entity_key = ? "
                        + "AND event_type = 'InvoiceMatched'", String.valueOf(invoiceId)) == 1);
    }

    @Test
    void priceVariancePutsTheEdiInvoiceOnHold() throws Exception {
        String poNo = createReceivedPo();
        MockMultipartFile file = new MockMultipartFile("file", "invoice.x12", "text/plain",
                invoice810(poNo, "INV-P1", "110", "100").getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/edi/inbound").file(file)).andExpect(status().isAccepted());
        long messageId = messageId(poNo);

        await().atMost(WAIT).until(() -> "PROCESSED".equals(messageStatus(messageId)));
        Map<String, Object> invoice = jdbc.queryForMap(
                "SELECT status, match_result FROM supplier_invoice WHERE edi_message_id = ?", messageId);
        assertEquals("ON_HOLD", invoice.get("STATUS"));
        org.hamcrest.MatcherAssert.assertThat(String.valueOf(invoice.get("MATCH_RESULT")),
                containsString("PRICE_VARIANCE"));
    }

    @Test
    void totalMismatchIsRejectedAndStoredAsFailed() throws Exception {
        String poNo = createReceivedPo();
        String payload = invoice810(poNo, "INV-T1", "100", "100").replace("TDS*140000", "TDS*140001");

        mockMvc.perform(post("/api/edi/inbound").contentType(MediaType.TEXT_PLAIN).content(payload))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("EDI_INVALID"))
                .andExpect(jsonPath("$.messageId").isNumber())
                .andExpect(jsonPath("$.errors[0]").value(containsString("TDS01")));

        long messageId = messageId(poNo);
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT status, transaction_set, invoice_no, accepted_invoice_key FROM edi_message WHERE id = ?",
                messageId);
        assertEquals("FAILED", row.get("STATUS"));
        assertEquals("810", row.get("TRANSACTION_SET"));
        assertEquals("INV-T1", row.get("INVOICE_NO"));
        assertEquals(null, row.get("ACCEPTED_INVOICE_KEY"));
        assertEquals(0, count("SELECT COUNT(*) FROM supplier_invoice WHERE po_no = ?", poNo));
        await().atMost(WAIT).until(() -> count(
                "SELECT COUNT(*) FROM audit_log WHERE entity_type = 'EDI_MESSAGE' AND entity_key = ? "
                        + "AND event_type = 'EdiInvoiceFailed'", String.valueOf(messageId)) == 1);
    }

    @Test
    void unknownPurchaseOrderIsRejectedAndStoredAsFailed() throws Exception {
        mockMvc.perform(post("/api/edi/inbound")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(invoice810("PO-NOPE-810", "INV-U1", "100", "100")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("EDI_INVALID"))
                .andExpect(jsonPath("$.errors[0]").value("Unknown purchase order: PO-NOPE-810"));

        assertEquals("FAILED", jdbc.queryForObject(
                "SELECT status FROM edi_message WHERE direction = 'IN' AND po_no = 'PO-NOPE-810'", String.class));
    }

    @Test
    void orderNotYetReceivedAndUnknownLineAreRejected() throws Exception {
        String approvedOnly = createApprovedPo();
        mockMvc.perform(post("/api/edi/inbound")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(invoice810(approvedOnly, "INV-S1", "100", "100")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EDI_CONFLICT"));

        String poNo = createReceivedPo();
        mockMvc.perform(post("/api/edi/inbound")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(invoice810(poNo, "INV-S2", "100", "100").replace("IT1*2*", "IT1*9*")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errors[0]").value(containsString("has no line 9")));
    }

    @Test
    void duplicateInvoiceNumberIsAConflict() throws Exception {
        String poNo = createReceivedPo();
        mockMvc.perform(post("/api/edi/inbound")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(invoice810(poNo, "INV-D1", "100", "100")))
                .andExpect(status().isAccepted());
        mockMvc.perform(post("/api/edi/inbound")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(invoice810(poNo, "INV-D1", "100", "100")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EDI_CONFLICT"))
                .andExpect(jsonPath("$.errors[0]").value(containsString("Duplicate invoice")));

        // A number already used by a manually entered invoice is a conflict as well.
        await().atMost(WAIT).until(() -> count(
                "SELECT COUNT(*) FROM supplier_invoice WHERE po_no = ? AND invoice_no = 'INV-D1'", poNo) == 1);
        mockMvc.perform(post("/api/invoices")
                        .header(DEMO_USER_HEADER, "buyer1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"invoiceNo":"INV-D2","supplierCode":"SUP001","poNo":"%s","invoiceDate":"2026-11-25",
                                 "currency":"JPY","lines":[{"poLineNo":1,"quantity":1,"unitPrice":100}]}
                                """.formatted(poNo)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/edi/inbound")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(invoice810(poNo, "INV-D2", "100", "100")))
                .andExpect(status().isConflict());
        assertEquals(2, count("SELECT COUNT(*) FROM supplier_invoice WHERE po_no = ?", poNo));
    }

    @Test
    void concurrentUploadsOfOneSupplierInvoiceForDifferentOrdersYieldOneAccepted() throws Exception {
        // Different POs take different row locks, so only the unique accepted_invoice_key serializes them.
        List<String> payloads = List.of(
                invoice810(createReceivedPo(), "INV-R1", "100", "100"),
                invoice810(createReceivedPo(), "INV-R1", "100", "100"));
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        CountDownLatch start = new CountDownLatch(1);

        List<Callable<EdiInboundService.Result>> tasks = payloads.stream().<Callable<EdiInboundService.Result>>map(
                payload -> () -> {
                    MockHttpServletRequest request = new MockHttpServletRequest();
                    request.addHeader(DEMO_USER_HEADER, "buyer1");
                    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
                    try {
                        start.await();
                        return tx.execute(status -> {
                            EdiInboundService.Result result = inboundService.receive810(payload);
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
                }).toList();

        ExecutorService executor = Executors.newFixedThreadPool(2);
        List<EdiInboundService.Outcome> outcomes = new ArrayList<>();
        try {
            List<Future<EdiInboundService.Result>> futures = new ArrayList<>();
            for (Callable<EdiInboundService.Result> task : tasks) {
                futures.add(executor.submit(task));
            }
            start.countDown();
            for (Future<EdiInboundService.Result> future : futures) {
                outcomes.add(future.get(30, TimeUnit.SECONDS).outcome());
            }
        } finally {
            executor.shutdownNow();
        }

        assertEquals(1, outcomes.stream().filter(o -> o == EdiInboundService.Outcome.ACCEPTED).count(),
                () -> "outcomes: " + outcomes);
        assertEquals(1, outcomes.stream().filter(o -> o == EdiInboundService.Outcome.CONFLICT).count(),
                () -> "outcomes: " + outcomes);
        await().atMost(WAIT).until(() -> count(
                "SELECT COUNT(*) FROM edi_message WHERE invoice_no = 'INV-R1' AND status = 'PROCESSED'") == 1);
        assertEquals(1, count("SELECT COUNT(*) FROM supplier_invoice WHERE invoice_no = 'INV-R1'"));
    }

    @Test
    void withoutCurThePurchaseOrderCurrencyIsUsed() throws Exception {
        String poNo = createReceivedPo();
        String payload = invoice810(poNo, "INV-C1", "100", "100").replace("CUR*SE*JPY~\n", "")
                .replace("SE*11*", "SE*10*");

        mockMvc.perform(post("/api/edi/inbound").contentType(MediaType.TEXT_PLAIN).content(payload))
                .andExpect(status().isAccepted());
        long messageId = messageId(poNo);
        await().atMost(WAIT).until(() -> "PROCESSED".equals(messageStatus(messageId)));
        assertEquals("JPY", jdbc.queryForObject(
                "SELECT currency FROM supplier_invoice WHERE edi_message_id = ?", String.class, messageId));
    }

    /** Golden 810 for {@code poNo}: line 1 qty 10, line 2 qty 4, with the given unit prices and matching TDS. */
    static String invoice810(String poNo, String invoiceNo, String price1, String price2) throws Exception {
        BigDecimal total = new BigDecimal(price1).multiply(BigDecimal.TEN).setScale(0, RoundingMode.HALF_UP)
                .add(new BigDecimal(price2).multiply(BigDecimal.valueOf(4)).setScale(0, RoundingMode.HALF_UP));
        return X12InvoiceReaderTests.golden()
                .replace("PO000123", poNo)
                .replace("INV-0001", invoiceNo)
                .replace("IT1*1*10*PC*100*", "IT1*1*10*PC*" + price1 + "*")
                .replace("IT1*2*4*BX*250.5*", "IT1*2*4*BX*" + price2 + "*")
                .replace("TDS*200200", "TDS*" + total.movePointRight(2).toPlainString());
    }

    private long messageId(String poNo) {
        return jdbc.queryForObject(
                "SELECT MAX(id) FROM edi_message WHERE direction = 'IN' AND po_no = ?", Long.class, poNo);
    }

    private String messageStatus(long id) {
        return jdbc.queryForObject("SELECT status FROM edi_message WHERE id = ?", String.class, id);
    }

    private long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }

    /** Approved PO (line 1: 10 x ITM001 @100, line 2: 4 x ITM003 @100), fully received. */
    private String createReceivedPo() throws Exception {
        String poNo = createApprovedPo();
        mockMvc.perform(post("/api/receiving/receipts")
                        .header(DEMO_USER_HEADER, "buyer1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"poNo":"%s","receivedDate":"2026-11-24",
                                 "lines":[{"poLineNo":1,"receivedQty":10},{"poLineNo":2,"receivedQty":4}]}
                                """.formatted(poNo)))
                .andExpect(status().isCreated());
        await().atMost(WAIT).until(() -> "RECEIVED".equals(jdbc.queryForObject(
                "SELECT status FROM purchase_order WHERE po_no = ?", String.class, poNo)));
        return poNo;
    }

    private String createApprovedPo() throws Exception {
        String body = """
                {"supplierCode":"SUP001","plantCode":"PLT001","orderDate":"2026-11-18","lines":[
                  {"itemCode":"ITM001","quantity":10,"unitPrice":100},
                  {"itemCode":"ITM003","quantity":4,"unitPrice":100}]}
                """;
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
