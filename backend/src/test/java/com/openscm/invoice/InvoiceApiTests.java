package com.openscm.invoice;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Not @Transactional: PO status updates and audit rows are written by async after-commit listeners. */
@SpringBootTest
@AutoConfigureMockMvc
class InvoiceApiTests {

    private static final String DEMO_USER_HEADER = "X-Demo-User";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    InvoiceService invoiceService;

    @Autowired
    PlatformTransactionManager transactionManager;

    @AfterEach
    void cleanup() {
        jdbcTemplate.execute("DELETE FROM audit_log");
        jdbcTemplate.execute("DELETE FROM event_publication");
        jdbcTemplate.execute("DELETE FROM supplier_invoice_line");
        jdbcTemplate.execute("DELETE FROM supplier_invoice");
        jdbcTemplate.execute("DELETE FROM goods_receipt_line");
        jdbcTemplate.execute("DELETE FROM goods_receipt");
        jdbcTemplate.execute("DELETE FROM purchase_order_line");
        jdbcTemplate.execute("DELETE FROM purchase_order");
    }

    @Test
    void fullMatchIsMatchedAndAudited() throws Exception {
        String poNo = createReceivedPo(10, 10);

        long id = createInvoice("INV-001", poNo, "SUP001", "JPY", line(1, 10, 100));
        mockMvc.perform(get("/api/invoices/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("MATCHED"))
                .andExpect(jsonPath("$.createdBy").value("buyer1"))
                .andExpect(jsonPath("$.totalAmount").value(1000))
                .andExpect(jsonPath("$.match.matched").value(true))
                .andExpect(jsonPath("$.match.lines[0].orderedQty").value(10))
                .andExpect(jsonPath("$.match.lines[0].receivedQty").value(10))
                .andExpect(jsonPath("$.match.lines[0].invoicedQty").value(10))
                .andExpect(jsonPath("$.match.lines[0].poUnitPrice").value(100))
                .andExpect(jsonPath("$.match.lines[0].reasons.length()").value(0));

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertEquals(1, countAudit(id, "InvoiceMatched")));
    }

    @Test
    void quantityOverReceivedPutsInvoiceOnHold() throws Exception {
        String poNo = createReceivedPo(10, 4);

        long id = createInvoice("INV-001", poNo, "SUP001", "JPY", line(1, 6, 100));
        mockMvc.perform(get("/api/invoices/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ON_HOLD"))
                .andExpect(jsonPath("$.match.matched").value(false))
                .andExpect(jsonPath("$.match.lines[0].receivedQty").value(4))
                .andExpect(jsonPath("$.match.lines[0].invoicedQty").value(6))
                .andExpect(jsonPath("$.match.lines[0].reasons[0]").value("QTY_EXCEEDS_RECEIVED"));

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertEquals(1, countAudit(id, "InvoicePutOnHold")));
    }

    @Test
    void priceOutsideToleranceIsHeldAndInsideIsMatched() throws Exception {
        String poNo = createReceivedPo(10, 10);

        mockMvc.perform(post("/api/invoices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invoiceBody("INV-OUT", poNo, "SUP001", "JPY", line(1, 2, 102.01))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ON_HOLD"))
                .andExpect(jsonPath("$.match.lines[0].reasons[0]").value("PRICE_VARIANCE"));

        // 2% exactly is still within tolerance, as is a discount of the same size.
        mockMvc.perform(post("/api/invoices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invoiceBody("INV-IN", poNo, "SUP001", "JPY", line(1, 2, 102))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("MATCHED"));
        mockMvc.perform(post("/api/invoices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invoiceBody("INV-LOW", poNo, "SUP001", "JPY", line(1, 2, 98))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("MATCHED"));
    }

    @Test
    void supplierAndCurrencyMustEqualThePurchaseOrders() throws Exception {
        String poNo = createReceivedPo(10, 10);

        mockMvc.perform(post("/api/invoices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invoiceBody("INV-001", poNo, "SUP999", "USD", line(1, 1, 100))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ON_HOLD"))
                .andExpect(jsonPath("$.match.lines[0].reasons[?(@ == 'SUPPLIER_MISMATCH')]").exists())
                .andExpect(jsonPath("$.match.lines[0].reasons[?(@ == 'CURRENCY_MISMATCH')]").exists());
    }

    @Test
    void rematchAfterMoreGoodsReceivedMatches() throws Exception {
        String poNo = createReceivedPo(10, 4);
        long id = createInvoice("INV-001", poNo, "SUP001", "JPY", line(1, 6, 100));
        assertStatus(id, "ON_HOLD");

        postReceipt(poNo, "[{\"poLineNo\":1,\"receivedQty\":6}]");

        mockMvc.perform(post("/api/invoices/" + id + "/rematch").header(DEMO_USER_HEADER, "buyer2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("MATCHED"))
                .andExpect(jsonPath("$.match.lines[0].receivedQty").value(10));
    }

    @Test
    void laterInvoicesCountEarlierOnesTowardsTheReceivedQuantity() throws Exception {
        String poNo = createReceivedPo(10, 10);

        long first = createInvoice("INV-001", poNo, "SUP001", "JPY", line(1, 6, 100));
        long second = createInvoice("INV-002", poNo, "SUP001", "JPY", line(1, 6, 100));

        assertStatus(first, "MATCHED");
        assertStatus(second, "ON_HOLD");
        mockMvc.perform(get("/api/invoices/" + second))
                .andExpect(jsonPath("$.match.lines[0].invoicedQty").value(12));

        // Rematching the earlier invoice is not affected by the later one.
        mockMvc.perform(post("/api/invoices/" + first + "/rematch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("MATCHED"));

        mockMvc.perform(get("/api/invoices/orders/" + poNo + "/billing"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].invoicedQty").value(12))
                .andExpect(jsonPath("$.lines[0].billableQty").value(0))
                .andExpect(jsonPath("$.lines[0].poUnitPrice").value(100));
    }

    @Test
    void holdReleaseNeedsCommentAndAnotherUser() throws Exception {
        String poNo = createReceivedPo(10, 4);
        long id = createInvoice("INV-001", poNo, "SUP001", "JPY", line(1, 6, 100));

        mockMvc.perform(post("/api/invoices/" + id + "/approve-payment"))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/invoices/" + id + "/release-hold")
                        .header(DEMO_USER_HEADER, "buyer2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.comment").exists());

        mockMvc.perform(post("/api/invoices/" + id + "/release-hold")
                        .header(DEMO_USER_HEADER, "buyer1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"Supplier confirmed partial shipment\"}"))
                .andExpect(status().isForbidden());
        assertStatus(id, "ON_HOLD");

        mockMvc.perform(post("/api/invoices/" + id + "/release-hold")
                        .header(DEMO_USER_HEADER, "approver1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"Supplier confirmed partial shipment\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED_FOR_PAYMENT"))
                .andExpect(jsonPath("$.approvedBy").value("approver1"))
                .andExpect(jsonPath("$.releaseComment").value("Supplier confirmed partial shipment"));

        mockMvc.perform(post("/api/invoices/" + id + "/rematch"))
                .andExpect(status().isConflict());

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
            assertEquals(1, countAudit(id, "InvoicePutOnHold"));
            assertEquals(1, countAudit(id, "InvoiceApprovedForPayment"));
        });
    }

    @Test
    void rejectedInvoiceNoLongerCountsTowardsInvoicedQuantity() throws Exception {
        String poNo = createReceivedPo(10, 4);
        long held = createInvoice("INV-001", poNo, "SUP001", "JPY", line(1, 6, 100));
        assertStatus(held, "ON_HOLD");

        mockMvc.perform(post("/api/invoices/" + held + "/reject")
                        .header(DEMO_USER_HEADER, "approver1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.comment").exists());
        mockMvc.perform(post("/api/invoices/" + held + "/reject")
                        .header(DEMO_USER_HEADER, "buyer1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"Wrong quantity\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/invoices/" + held + "/reject")
                        .header(DEMO_USER_HEADER, "approver1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":99,\"comment\":\"Wrong quantity\"}"))
                .andExpect(status().isConflict());
        assertStatus(held, "ON_HOLD");

        mockMvc.perform(post("/api/invoices/" + held + "/reject")
                        .header(DEMO_USER_HEADER, "approver1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"Wrong quantity\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectedBy").value("approver1"))
                .andExpect(jsonPath("$.rejectComment").value("Wrong quantity"));

        mockMvc.perform(post("/api/invoices/" + held + "/reject")
                        .header(DEMO_USER_HEADER, "approver1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"Again\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/invoices/" + held + "/rematch"))
                .andExpect(status().isConflict());

        long corrected = createInvoice("INV-001-R", poNo, "SUP001", "JPY", line(1, 4, 100));
        assertStatus(corrected, "MATCHED");
        mockMvc.perform(get("/api/invoices/orders/" + poNo + "/billing"))
                .andExpect(jsonPath("$.lines[0].invoicedQty").value(4));

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertEquals(1, countAudit(held, "InvoiceRejected")));
    }

    @Test
    void approvePaymentOnlyFromMatchedWithOptimisticLocking() throws Exception {
        String poNo = createReceivedPo(10, 10);
        long id = createInvoice("INV-001", poNo, "SUP001", "JPY", line(1, 10, 100));

        mockMvc.perform(post("/api/invoices/" + id + "/approve-payment")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":99}"))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/invoices/" + id + "/approve-payment")
                        .header(DEMO_USER_HEADER, "approver1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED_FOR_PAYMENT"))
                .andExpect(jsonPath("$.approvedBy").value("approver1"));

        mockMvc.perform(post("/api/invoices/" + id + "/approve-payment"))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/invoices/99999/approve-payment"))
                .andExpect(status().isNotFound());
    }

    @Test
    void concurrentInvoicesCannotOverBill() throws Exception {
        String poNo = createReceivedPo(10, 10);
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        CountDownLatch start = new CountDownLatch(1);

        List<Callable<InvoiceDetail>> tasks = new ArrayList<>();
        for (String invoiceNo : List.of("INV-A", "INV-B")) {
            InvoiceService.CreateInput input = new InvoiceService.CreateInput(
                    invoiceNo,
                    "SUP001",
                    poNo,
                    LocalDate.of(2026, 11, 25),
                    "JPY",
                    List.of(new InvoiceService.LineInput(1, new BigDecimal("6"), new BigDecimal("100"))));
            tasks.add(() -> {
                // The dev-profile current-user provider reads the X-Demo-User header from the bound request.
                MockHttpServletRequest request = new MockHttpServletRequest();
                request.addHeader(DEMO_USER_HEADER, "buyer1");
                RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
                try {
                    start.await();
                    return tx.execute(txStatus -> {
                        InvoiceDetail detail = invoiceService.create(input);
                        // Hold the transaction open so an unlocked competitor would read the same invoiced total.
                        try {
                            Thread.sleep(500);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                        return detail;
                    });
                } finally {
                    RequestContextHolder.resetRequestAttributes();
                }
            });
        }

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<InvoiceDetail>> futures = tasks.stream().map(executor::submit).toList();
            start.countDown();

            int matched = 0;
            int onHold = 0;
            for (Future<InvoiceDetail> future : futures) {
                InvoiceDetail detail = future.get(20, TimeUnit.SECONDS);
                if (detail.status() == InvoiceStatus.MATCHED) {
                    matched++;
                } else {
                    onHold++;
                    assertEquals(
                            List.of(MatchReason.QTY_EXCEEDS_RECEIVED), detail.match().lines().get(0).reasons());
                }
            }
            assertEquals(1, matched);
            assertEquals(1, onHold);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void rejectsDuplicateInvoiceNumbersAndOrdersNotYetReceived() throws Exception {
        String poNo = createReceivedPo(10, 10);
        createInvoice("INV-001", poNo, "SUP001", "JPY", line(1, 1, 100));

        mockMvc.perform(post("/api/invoices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invoiceBody("INV-001", poNo, "SUP001", "JPY", line(1, 1, 100))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_INVOICE_NO"));

        String approvedOnly = createApprovedPo(10, 10);
        mockMvc.perform(post("/api/invoices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invoiceBody("INV-002", approvedOnly, "SUP001", "JPY", line(1, 1, 100))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PO_NOT_INVOICEABLE"));
    }

    @Test
    void validatesRequestAndFiltersList() throws Exception {
        String poNo = createReceivedPo(10, 4);

        mockMvc.perform(post("/api/invoices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invoiceBody("INV-001", poNo, "SUP001", "JPY", line(9, 1, 100))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['lines[0].poLineNo']").exists());
        mockMvc.perform(post("/api/invoices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invoiceBody("INV-001", poNo, "SUP001", "JPY", line(1, 0, 100))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['lines[0].quantity']").exists());
        mockMvc.perform(post("/api/invoices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invoiceBody("INV-001", "PO-0000-000000", "SUP001", "JPY", line(1, 1, 100))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.poNo").exists());

        createInvoice("INV-OK", poNo, "SUP001", "JPY", line(1, 4, 100));
        createInvoice("INV-HOLD", poNo, "SUP001", "JPY", line(1, 2, 100));

        mockMvc.perform(get("/api/invoices").param("poNo", poNo))
                .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(get("/api/invoices").param("poNo", poNo).param("status", "ON_HOLD"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].invoiceNo").value("INV-HOLD"));
        mockMvc.perform(get("/api/invoices").param("status", "BOGUS"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/invoices/99999"))
                .andExpect(status().isNotFound());
    }

    private static String line(int poLineNo, int qty, double unitPrice) {
        return "{\"poLineNo\":" + poLineNo + ",\"quantity\":" + qty + ",\"unitPrice\":" + unitPrice + "}";
    }

    private static String invoiceBody(String invoiceNo, String poNo, String supplier, String currency, String... lines) {
        return "{\"invoiceNo\":\"" + invoiceNo + "\",\"supplierCode\":\"" + supplier + "\",\"poNo\":\"" + poNo
                + "\",\"invoiceDate\":\"2026-11-25\",\"currency\":\"" + currency + "\",\"lines\":["
                + String.join(",", lines) + "]}";
    }

    private long createInvoice(String invoiceNo, String poNo, String supplier, String currency, String... lines)
            throws Exception {
        String json = mockMvc.perform(post("/api/invoices")
                        .header(DEMO_USER_HEADER, "buyer1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invoiceBody(invoiceNo, poNo, supplier, currency, lines)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(json).get("id").asLong();
    }

    private void assertStatus(long id, String expected) throws Exception {
        String json = mockMvc.perform(get("/api/invoices/" + id))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertEquals(expected, objectMapper.readTree(json).get("status").asText());
    }

    /** Approved PO (line 1 qty {@code qty1} @100, line 2 qty 5 @100) with {@code receivedQty1} received on line 1. */
    private String createReceivedPo(int qty1, int receivedQty1) throws Exception {
        String poNo = createApprovedPo(qty1, 5);
        postReceipt(poNo, "[{\"poLineNo\":1,\"receivedQty\":" + receivedQty1 + "}]");
        awaitPoStatus(poNo, "PARTIALLY_RECEIVED");
        return poNo;
    }

    private void postReceipt(String poNo, String linesJson) throws Exception {
        mockMvc.perform(post("/api/receiving/receipts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"poNo\":\"" + poNo + "\",\"receivedDate\":\"2026-11-20\",\"lines\":" + linesJson + "}"))
                .andExpect(status().isCreated());
    }

    private void awaitPoStatus(String poNo, String expected) {
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
            String json = mockMvc.perform(get("/api/purchasing/orders/" + poNo))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            assertEquals(expected, objectMapper.readTree(json).get("status").asText());
        });
    }

    private int countAudit(long invoiceId, String eventType) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_log WHERE entity_type = 'INVOICE' AND entity_key = ? AND event_type = ?",
                Integer.class,
                String.valueOf(invoiceId),
                eventType);
    }

    private String createApprovedPo(int qty1, int qty2) throws Exception {
        String body = """
                {
                  "supplierCode": "SUP001",
                  "plantCode": "PLT001",
                  "orderDate": "2026-11-18",
                  "lines": [
                    { "itemCode": "ITM001", "quantity": %d, "unitPrice": 100 },
                    { "itemCode": "ITM001", "quantity": %d, "unitPrice": 100 }
                  ]
                }
                """.formatted(qty1, qty2);
        String json = mockMvc.perform(post("/api/purchasing/orders")
                        .header(DEMO_USER_HEADER, "buyer1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String poNo = objectMapper.readTree(json).get("poNo").asText();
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
