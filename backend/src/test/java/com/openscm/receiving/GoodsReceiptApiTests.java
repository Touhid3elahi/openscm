package com.openscm.receiving;

import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.matchesPattern;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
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
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Not @Transactional: PO status updates and audit rows are written by async after-commit listeners. */
@SpringBootTest
@AutoConfigureMockMvc
class GoodsReceiptApiTests {

    private static final String DEMO_USER_HEADER = "X-Demo-User";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    GoodsReceiptService goodsReceiptService;

    @Autowired
    PlatformTransactionManager transactionManager;

    @AfterEach
    void cleanup() {
        jdbcTemplate.execute("DELETE FROM audit_log");
        jdbcTemplate.execute("DELETE FROM event_publication");
        jdbcTemplate.execute("DELETE FROM goods_receipt_line");
        jdbcTemplate.execute("DELETE FROM goods_receipt");
        jdbcTemplate.execute("DELETE FROM purchase_order_line");
        jdbcTemplate.execute("DELETE FROM purchase_order");
    }

    @Test
    void postsReceiptAgainstApprovedOrder() throws Exception {
        String poNo = createApprovedPo(10, 5);

        mockMvc.perform(post("/api/receiving/receipts")
                        .header(DEMO_USER_HEADER, "buyer1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(receiptBody(poNo, "2026-11-20", "[{\"poLineNo\":1,\"receivedQty\":4}]")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.grNo").value(matchesPattern("GR-20261120-\\d{4}")))
                .andExpect(jsonPath("$.poNo").value(poNo))
                .andExpect(jsonPath("$.receivedBy").value("buyer1"))
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.lines[0].itemCode").value("ITM001"))
                .andExpect(jsonPath("$.lines[0].receivedQty").value(4));

        awaitPoStatus(poNo, "PARTIALLY_RECEIVED");

        mockMvc.perform(get("/api/receiving/receipts").param("poNo", poNo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].poNo").value(poNo));

        mockMvc.perform(get("/api/receiving/orders/" + poNo + "/progress"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].orderedQty").value(10))
                .andExpect(jsonPath("$.lines[0].receivedQty").value(4))
                .andExpect(jsonPath("$.lines[0].remainingQty").value(6))
                .andExpect(jsonPath("$.lines[1].receivedQty").value(0));
    }

    @Test
    void partialThenFullReceiptMovesOrderToReceivedAndIsAudited() throws Exception {
        String poNo = createApprovedPo(10, 5);

        String firstGrNo = postReceipt(poNo, "[{\"poLineNo\":1,\"receivedQty\":10}]");
        awaitPoStatus(poNo, "PARTIALLY_RECEIVED");

        mockMvc.perform(post("/api/receiving/receipts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(receiptBody(poNo, "2026-11-21", "[{\"poLineNo\":2,\"receivedQty\":5}]")))
                .andExpect(status().isCreated());
        awaitPoStatus(poNo, "RECEIVED");

        mockMvc.perform(get("/api/receiving/receipts/" + firstGrNo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grNo").value(firstGrNo));
        mockMvc.perform(get("/api/receiving/receipts/GR-00000000-9999"))
                .andExpect(status().isNotFound());

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
            assertEquals(2, countAudit("GOODS_RECEIPT", "GoodsReceiptPosted"));
            assertEquals(2, countAudit("PURCHASE_ORDER", "PurchaseOrderReceiptStatusChanged"));
        });

        // A fully received order cannot receive anything more.
        mockMvc.perform(post("/api/receiving/receipts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(receiptBody(poNo, "2026-11-22", "[{\"poLineNo\":1,\"receivedQty\":1}]")))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectsOverReceiptWith422AndLineInfo() throws Exception {
        String poNo = createApprovedPo(10, 5);
        postReceipt(poNo, "[{\"poLineNo\":1,\"receivedQty\":7}]");

        mockMvc.perform(post("/api/receiving/receipts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(receiptBody(poNo, "2026-11-21", "[{\"poLineNo\":1,\"receivedQty\":4}]")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.lines[0].poLineNo").value(1))
                .andExpect(jsonPath("$.lines[0].itemCode").value("ITM001"))
                .andExpect(jsonPath("$.lines[0].orderedQty").value(10))
                .andExpect(jsonPath("$.lines[0].alreadyReceivedQty").value(7))
                .andExpect(jsonPath("$.lines[0].requestedQty").value(4))
                .andExpect(jsonPath("$.lines[0].remainingQty").value(3));

        assertEquals(1, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM goods_receipt", Integer.class));
    }

    @Test
    void concurrentReceiptsCannotOverReceive() throws Exception {
        String poNo = createApprovedPo(10, 5);
        String body = "[{\"poLineNo\":1,\"receivedQty\":6}]";
        GoodsReceiptService.PostInput input = new GoodsReceiptService.PostInput(
                poNo, LocalDate.of(2026, 11, 20), null, List.of(new GoodsReceiptService.LineInput(1, new BigDecimal("6"))));
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Object> task = () -> {
            // The dev-profile current-user provider reads the X-Demo-User header from the bound request.
            MockHttpServletRequest request = new MockHttpServletRequest();
            request.addHeader(DEMO_USER_HEADER, "buyer1");
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
            try {
                start.await();
                return tx.execute(status -> {
                    GoodsReceiptDetail detail = goodsReceiptService.post(input);
                    // Hold the transaction open so an unlocked competitor would read the same received total.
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
        };

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<Object>> futures = List.of(executor.submit(task), executor.submit(task));
            start.countDown();

            int succeeded = 0;
            int overReceipts = 0;
            for (Future<Object> future : futures) {
                try {
                    future.get(20, TimeUnit.SECONDS);
                    succeeded++;
                } catch (ExecutionException e) {
                    assertInstanceOf(OverReceiptException.class, e.getCause());
                    overReceipts++;
                }
            }
            assertEquals(1, succeeded);
            assertEquals(1, overReceipts);
        } finally {
            executor.shutdownNow();
        }

        assertEquals(1, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM goods_receipt", Integer.class));
        assertEquals(
                0,
                new BigDecimal("6").compareTo(jdbcTemplate.queryForObject(
                        "SELECT SUM(received_qty) FROM goods_receipt_line", BigDecimal.class)));

        // The HTTP layer maps the same exception to 422.
        mockMvc.perform(post("/api/receiving/receipts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(receiptBody(poNo, "2026-11-21", body)))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void rejectsReceiptForNonApprovedOrder() throws Exception {
        String poNo = createDraftPo(10, 5);

        mockMvc.perform(post("/api/receiving/receipts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(receiptBody(poNo, "2026-11-20", "[{\"poLineNo\":1,\"receivedQty\":1}]")))
                .andExpect(status().isConflict());

        assertEquals(0, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM goods_receipt", Integer.class));
    }

    @Test
    void validatesRequest() throws Exception {
        String poNo = createApprovedPo(10, 5);

        mockMvc.perform(post("/api/receiving/receipts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(receiptBody(poNo, "2026-11-20", "[{\"poLineNo\":1,\"receivedQty\":0}]")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['lines[0].receivedQty']").exists());

        mockMvc.perform(post("/api/receiving/receipts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(receiptBody(poNo, "2026-11-20", "[{\"poLineNo\":9,\"receivedQty\":1}]")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['lines[0].poLineNo']").exists());

        mockMvc.perform(post("/api/receiving/receipts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(receiptBody(
                                poNo,
                                "2026-11-20",
                                "[{\"poLineNo\":1,\"receivedQty\":1},{\"poLineNo\":1,\"receivedQty\":1}]")))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/receiving/receipts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(receiptBody("PO-0000-000000", "2026-11-20", "[{\"poLineNo\":1,\"receivedQty\":1}]")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.poNo").exists());
    }

    private String receiptBody(String poNo, String receivedDate, String linesJson) {
        return "{\"poNo\":\"" + poNo + "\",\"receivedDate\":\"" + receivedDate + "\",\"lines\":" + linesJson + "}";
    }

    private String postReceipt(String poNo, String linesJson) throws Exception {
        String json = mockMvc.perform(post("/api/receiving/receipts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(receiptBody(poNo, "2026-11-20", linesJson)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(json).get("grNo").asText();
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

    private int countAudit(String entityType, String eventType) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_log WHERE entity_type = ? AND event_type = ?",
                Integer.class,
                entityType,
                eventType);
    }

    private String createDraftPo(int qty1, int qty2) throws Exception {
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
        return objectMapper.readTree(json).get("poNo").asText();
    }

    private String createApprovedPo(int qty1, int qty2) throws Exception {
        String poNo = createDraftPo(qty1, qty2);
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
