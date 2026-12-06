package com.openscm.shipping;

import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Not @Transactional: expected receipts, PO status and audit rows are written by async after-commit listeners. */
@SpringBootTest
@AutoConfigureMockMvc
class ShippingApiTests {

    private static final String USER = "X-Demo-User";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ShipmentService shipmentService;

    @Autowired
    PlatformTransactionManager transactionManager;

    @AfterEach
    void cleanup() {
        jdbc.execute("DELETE FROM shipment_package_line");
        jdbc.execute("UPDATE shipment_package SET parent_package_id = NULL");
        jdbc.execute("DELETE FROM shipment_package");
        jdbc.execute("DELETE FROM shipment");
        jdbc.execute("DELETE FROM expected_receipt_line");
        jdbc.execute("DELETE FROM expected_receipt");
        jdbc.execute("DELETE FROM goods_receipt_line");
        jdbc.execute("DELETE FROM goods_receipt");
        jdbc.execute("DELETE FROM audit_log");
    }

    // ---- packing rules ----

    @Test
    void packingRulesForSingleMixedAndMaster() throws Exception {
        String poNo = createApprovedPo("SUP001", 10, 10);

        // SINGLE with two items
        createShipment("supplier1", poNo, "[{\"type\":\"SINGLE\",\"lines\":[" + line(1, 1) + "," + line(2, 1) + "]}]")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("PACKING_INVALID"));
        // MIXED with one item
        createShipment("supplier1", poNo, "[{\"type\":\"MIXED\",\"lines\":[" + line(1, 1) + "]}]")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("PACKING_INVALID"));
        // MASTER with lines
        createShipment("supplier1", poNo, "[{\"type\":\"MASTER\",\"lines\":[" + line(1, 1) + "]}]")
                .andExpect(status().isUnprocessableEntity());
        // child of a non-MASTER package
        createShipment("supplier1", poNo, "[{\"type\":\"SINGLE\",\"lines\":[" + line(1, 1) + "]},"
                + "{\"type\":\"SINGLE\",\"parentIndex\":0,\"lines\":[" + line(2, 1) + "]}]")
                .andExpect(status().isUnprocessableEntity());
        // unknown PO line
        createShipment("supplier1", poNo, "[{\"type\":\"SINGLE\",\"lines\":[" + line(9, 1) + "]}]")
                .andExpect(status().isUnprocessableEntity());

        // valid: master pallet with two mixed cartons + one single carton
        String valid = masterWithTwoMixed(2, 1);
        valid = valid.substring(0, valid.length() - 1) + ",{\"type\":\"SINGLE\",\"lines\":[" + line(1, 1) + "]}]";
        JsonNode shipment = json(createShipment("supplier1", poNo, valid)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.supplierCode").value("SUP001"))
                .andExpect(jsonPath("$.shipmentNo").value(org.hamcrest.Matchers.matchesPattern("SHP-\\d{8}-\\d{4,}")))
                .andExpect(jsonPath("$.packages.length()").value(4))
                .andExpect(jsonPath("$.packages[0].packageType").value("MASTER"))
                .andExpect(jsonPath("$.packages[0].childCount").value(2))
                .andExpect(jsonPath("$.lineTotals[0].qty").value(5))
                .andExpect(jsonPath("$.lineTotals[1].qty").value(2)));
        long id = shipment.get("id").asLong();

        // An empty MASTER can be added to a draft but blocks confirmation.
        JsonNode withEmptyMaster = json(mockMvc.perform(post("/api/shipping/shipments/" + id + "/packages")
                        .header(USER, "supplier1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0,\"type\":\"MASTER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1)));
        mockMvc.perform(post("/api/shipping/shipments/" + id + "/confirm")
                        .header(USER, "supplier1").contentType(MediaType.APPLICATION_JSON).content("{\"version\":1}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("PACKING_INVALID"));

        // Stale version -> 409; removing the empty master with the current version works.
        long emptyMaster = withEmptyMaster.get("packages").get(4).get("id").asLong();
        mockMvc.perform(delete("/api/shipping/shipments/" + id + "/packages/" + emptyMaster + "?version=0")
                        .header(USER, "supplier1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SHIPMENT_CONFLICT"));
        mockMvc.perform(delete("/api/shipping/shipments/" + id + "/packages/" + emptyMaster + "?version=1")
                        .header(USER, "supplier1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.packages.length()").value(4));

        mockMvc.perform(put("/api/shipping/shipments/" + id)
                        .header(USER, "supplier1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":2,\"shipDate\":\"2026-12-01\",\"carrier\":\"Yamato\",\"trackingNo\":\"TRK-1\",\"eta\":\"2026-12-03\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.carrier").value("Yamato"));

        mockMvc.perform(post("/api/shipping/shipments/" + id + "/confirm")
                        .header(USER, "supplier1").contentType(MediaType.APPLICATION_JSON).content("{\"version\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.confirmedBy").value("supplier1"));

        // Confirmed shipments are read-only.
        mockMvc.perform(post("/api/shipping/shipments/" + id + "/confirm")
                        .header(USER, "supplier1").contentType(MediaType.APPLICATION_JSON).content("{\"version\":4}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SHIPMENT_STATE"));
        awaitExpectedReceipt(poNo);
    }

    @Test
    void poMustBeApprovedOrPartiallyReceived() throws Exception {
        String body = """
                {"supplierCode":"SUP001","plantCode":"PLT001","orderDate":"2026-11-18","lines":[
                  {"itemCode":"ITM001","quantity":10,"unitPrice":100}]}
                """;
        String poNo = json(mockMvc.perform(post("/api/purchasing/orders").header(USER, "buyer1")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())).get("poNo").asText();

        createShipment("supplier1", poNo, "[{\"type\":\"SINGLE\",\"lines\":[" + line(1, 1) + "]}]")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PO_NOT_SHIPPABLE"));
    }

    // ---- over-shipment ----

    @Test
    void overShipmentIsBlockedAndCountsConfirmedShipments() throws Exception {
        String poNo = createApprovedPo("SUP001", 10, 4);

        createShipment("supplier1", poNo, "[{\"type\":\"SINGLE\",\"lines\":[" + line(1, 11) + "]}]")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("OVER_SHIPMENT"))
                .andExpect(jsonPath("$.lines[0].poLineNo").value(1))
                .andExpect(jsonPath("$.lines[0].remainingQty").value(10));

        long first = json(createShipment("supplier1", poNo, "[{\"type\":\"SINGLE\",\"lines\":[" + line(1, 7) + "]}]")
                .andExpect(status().isCreated())).get("id").asLong();
        confirm(first, 0).andExpect(status().isOk());

        // 7 in transit: only 3 left
        mockMvc.perform(get("/api/shipping/orders/" + poNo + "/shippable").header(USER, "supplier1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].inTransitQty").value(7))
                .andExpect(jsonPath("$.lines[0].remainingQty").value(3));
        createShipment("supplier1", poNo, "[{\"type\":\"SINGLE\",\"lines\":[" + line(1, 4) + "]}]")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.lines[0].inTransitQty").value(7));
        awaitExpectedReceipt(poNo);
    }

    @Test
    void concurrentConfirmationsCannotOverShip() throws Exception {
        String poNo = createApprovedPo("SUP001", 10, 4);
        long a = json(createShipment("supplier1", poNo, "[{\"type\":\"SINGLE\",\"lines\":[" + line(1, 6) + "]}]")
                .andExpect(status().isCreated())).get("id").asLong();
        long b = json(createShipment("supplier1", poNo, "[{\"type\":\"SINGLE\",\"lines\":[" + line(1, 6) + "]}]")
                .andExpect(status().isCreated())).get("id").asLong();

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<Object>> futures = List.of(
                    executor.submit(confirmTask(tx, start, a)), executor.submit(confirmTask(tx, start, b)));
            start.countDown();
            int confirmed = 0;
            int rejected = 0;
            for (Future<Object> f : futures) {
                try {
                    f.get(30, TimeUnit.SECONDS);
                    confirmed++;
                } catch (ExecutionException e) {
                    assertInstanceOf(OverShipmentException.class, e.getCause());
                    rejected++;
                }
            }
            assertEquals(1, confirmed);
            assertEquals(1, rejected);
        } finally {
            executor.shutdownNow();
        }
        assertEquals(1, count("SELECT COUNT(*) FROM shipment WHERE po_no = ? AND status = 'CONFIRMED'", poNo));
        assertEquals(1, count("SELECT COUNT(*) FROM shipment WHERE po_no = ? AND status = 'DRAFT'", poNo));
        awaitExpectedReceipt(poNo);
    }

    private Callable<Object> confirmTask(TransactionTemplate tx, CountDownLatch start, long shipmentId) {
        return () -> {
            MockHttpServletRequest request = new MockHttpServletRequest();
            request.addHeader(USER, "supplier1");
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
            try {
                start.await();
                return tx.execute(s -> {
                    Object result = shipmentService.confirm(shipmentId, 0).orElseThrow();
                    // Hold the transaction so an unlocked competitor would read the same remaining quantity.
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
    }

    // ---- supplier scope ----

    @Test
    void supplierCannotSeeOtherSuppliersOrdersOrShipments() throws Exception {
        String own = createApprovedPo("SUP001", 10, 4);
        String other = createApprovedPo("SUP002", 10, 4);

        mockMvc.perform(get("/api/purchasing/orders/" + other).header(USER, "supplier1"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/purchasing/orders/" + own).header(USER, "supplier1"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/purchasing/orders?supplierCode=SUP002&size=100").header(USER, "supplier1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].poNo", not(hasItem(other))))
                .andExpect(jsonPath("$.content[*].supplierCode", not(hasItem("SUP002"))))
                .andExpect(jsonPath("$.content[*].poNo", hasItem(own)));
        // Internal users still see everything.
        mockMvc.perform(get("/api/purchasing/orders/" + other).header(USER, "buyer1"))
                .andExpect(status().isOk());
        // Suppliers cannot change purchase orders.
        mockMvc.perform(post("/api/purchasing/orders/" + own + "/submit").header(USER, "supplier1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":2}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SUPPLIER_FORBIDDEN"));

        createShipment("supplier1", other, "[{\"type\":\"SINGLE\",\"lines\":[" + line(1, 1) + "]}]")
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(get("/api/shipping/orders/" + other + "/shippable").header(USER, "supplier1"))
                .andExpect(status().isNotFound());

        // A shipment for SUP002 entered by an internal user is invisible to supplier1.
        long otherShipment = json(createShipment("buyer1", other,
                "[{\"type\":\"SINGLE\",\"lines\":[" + line(1, 1) + "]}]").andExpect(status().isCreated()))
                .get("id").asLong();
        mockMvc.perform(get("/api/shipping/shipments/" + otherShipment).header(USER, "supplier1"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/shipping/shipments/" + otherShipment + "/confirm").header(USER, "supplier1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/shipping/shipments?size=100").header(USER, "supplier1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", not(hasItem((int) otherShipment))));
        mockMvc.perform(get("/api/shipping/shipments/" + otherShipment).header(USER, "buyer1"))
                .andExpect(status().isOk());
    }

    // ---- confirm -> expected receipt -> GR, cancel ----

    @Test
    void confirmCreatesPortalExpectedReceiptThatPrefillsGoodsReceiptAndBlocksCancel() throws Exception {
        String poNo = createApprovedPo("SUP001", 10, 4);
        JsonNode created = json(createShipment("supplier1", poNo, masterWithTwoMixed(3, 1))
                .andExpect(status().isCreated()));
        long id = created.get("id").asLong();
        String shipmentNo = created.get("shipmentNo").asText();
        confirm(id, 0).andExpect(status().isOk());

        JsonNode expected = awaitExpectedReceipt(poNo);
        assertEquals("PORTAL", expected.get("source").asText());
        assertEquals(shipmentNo, expected.get("shipmentId").asText());
        assertEquals("EXPECTED", expected.get("status").asText());
        assertTrue(expected.get("ediMessageId").isNull());
        assertEquals(2, expected.get("lines").size());
        assertEquals(0, new BigDecimal("6").compareTo(expected.get("lines").get(0).get("shippedQty").decimalValue()));
        assertEquals("OK", expected.get("lines").get(0).get("status").asText());

        // GR prefilled from the expected receipt
        mockMvc.perform(post("/api/receiving/receipts").header(USER, "buyer1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"poNo\":\"" + poNo + "\",\"receivedDate\":\"2026-12-02\",\"expectedReceiptId\":"
                                + expected.get("id").asLong() + ",\"lines\":[{\"poLineNo\":1,\"receivedQty\":6},"
                                + "{\"poLineNo\":2,\"receivedQty\":2}]}"))
                .andExpect(status().isCreated());

        // Received: not counted twice (ordered 10 - received 6, nothing in transit)
        mockMvc.perform(get("/api/shipping/orders/" + poNo + "/shippable").header(USER, "supplier1"))
                .andExpect(jsonPath("$.lines[0].receivedQty").value(6))
                .andExpect(jsonPath("$.lines[0].inTransitQty").value(0))
                .andExpect(jsonPath("$.lines[0].remainingQty").value(4));

        mockMvc.perform(post("/api/shipping/shipments/" + id + "/cancel").header(USER, "supplier1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SHIPMENT_RECEIVED"));

        await().atMost(Duration.ofSeconds(5)).until(() -> count(
                "SELECT COUNT(*) FROM audit_log WHERE entity_type = 'SHIPMENT' AND event_type = 'ShipmentConfirmed' AND entity_key = ?",
                shipmentNo) == 1);
    }

    @Test
    void cancelBeforeReceiptCancelsExpectedReceiptAndFreesQuantity() throws Exception {
        String poNo = createApprovedPo("SUP001", 10, 4);
        JsonNode created = json(createShipment("supplier1", poNo, "[{\"type\":\"SINGLE\",\"lines\":[" + line(1, 10) + "]}]")
                .andExpect(status().isCreated()));
        long id = created.get("id").asLong();
        String shipmentNo = created.get("shipmentNo").asText();
        confirm(id, 0).andExpect(status().isOk());
        awaitExpectedReceipt(poNo);

        mockMvc.perform(post("/api/shipping/shipments/" + id + "/cancel").header(USER, "supplier1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SHIPMENT_CONFLICT"));
        mockMvc.perform(post("/api/shipping/shipments/" + id + "/cancel").header(USER, "supplier1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledBy").value("supplier1"));

        await().atMost(Duration.ofSeconds(5)).until(() -> count(
                "SELECT COUNT(*) FROM expected_receipt WHERE po_no = ? AND status = 'CANCELLED'", poNo) == 1);
        mockMvc.perform(get("/api/shipping/orders/" + poNo + "/shippable").header(USER, "supplier1"))
                .andExpect(jsonPath("$.lines[0].remainingQty").value(10));
        await().atMost(Duration.ofSeconds(5)).until(() -> count(
                "SELECT COUNT(*) FROM audit_log WHERE event_type = 'ShipmentCancelled' AND entity_key = ?", shipmentNo) == 1);
    }

    // ---- labels ----

    @Test
    void labelPdfIsGeneratedAndReissueIncrementsCount() throws Exception {
        String poNo = createApprovedPo("SUP001", 10, 4);
        JsonNode created = json(createShipment("supplier1", poNo, masterWithTwoMixed(2, 1))
                .andExpect(status().isCreated()));
        long id = created.get("id").asLong();
        String shipmentNo = created.get("shipmentNo").asText();
        JsonNode carton = created.get("packages").get(1);
        long cartonId = carton.get("id").asLong();
        String packageNo = carton.get("packageNo").asText();

        // no labels for drafts
        mockMvc.perform(get("/api/shipping/packages/" + cartonId + "/label.pdf").header(USER, "supplier1"))
                .andExpect(status().isConflict());
        confirm(id, 0).andExpect(status().isOk());

        byte[] pdf = mockMvc.perform(get("/api/shipping/packages/" + cartonId + "/label.pdf").header(USER, "supplier1"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn().getResponse().getContentAsByteArray();
        PdfReader reader = new PdfReader(pdf);
        try {
            assertEquals(1, reader.getNumberOfPages());
            Rectangle size = reader.getPageSize(1);
            assertEquals(288f, size.getWidth(), 0.5f);
            assertEquals(432f, size.getHeight(), 0.5f);
            String text = new PdfTextExtractor(reader).getTextFromPage(1);
            assertTrue(text.contains(packageNo), text);
            assertTrue(text.contains(shipmentNo), text);
            assertTrue(text.contains(poNo), text);
            assertTrue(text.contains("ITM001"), text);
            assertTrue(text.contains("PLT001"), text);
        } finally {
            reader.close();
        }
        assertEquals(1, count("SELECT label_print_count FROM shipment_package WHERE id = ?", cartonId));
        assertEquals(0, count("SELECT COUNT(*) FROM audit_log WHERE event_type = 'LabelReissued' AND entity_key = ?", shipmentNo));

        // reissue
        mockMvc.perform(get("/api/shipping/packages/" + cartonId + "/label.pdf").header(USER, "supplier1"))
                .andExpect(status().isOk());
        assertEquals(2, count("SELECT label_print_count FROM shipment_package WHERE id = ?", cartonId));
        await().atMost(Duration.ofSeconds(5)).until(() -> count(
                "SELECT COUNT(*) FROM audit_log WHERE event_type = 'LabelReissued' AND entity_key = ?", shipmentNo) == 1);

        // print all: one page per package; the carton's print is its second reissue
        byte[] all = mockMvc.perform(get("/api/shipping/shipments/" + id + "/labels.pdf").header(USER, "supplier1"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        PdfReader allReader = new PdfReader(all);
        try {
            assertEquals(3, allReader.getNumberOfPages());
            assertTrue(new PdfTextExtractor(allReader).getTextFromPage(1).contains("2 packages"));
        } finally {
            allReader.close();
        }
        assertEquals(3, count("SELECT label_print_count FROM shipment_package WHERE id = ?", cartonId));
        await().atMost(Duration.ofSeconds(5)).until(() -> count(
                "SELECT COUNT(*) FROM audit_log WHERE event_type = 'LabelReissued' AND entity_key = ?", shipmentNo) == 2);

        awaitExpectedReceipt(poNo);
    }

    // ---- helpers ----

    /** Master pallet (index 0) with two MIXED cartons of lines 1 and 2. */
    private static String masterWithTwoMixed(int qtyLine1, int qtyLine2) {
        return "[{\"type\":\"MASTER\"},"
                + "{\"type\":\"MIXED\",\"parentIndex\":0,\"lines\":[" + line(1, qtyLine1) + "," + line(2, qtyLine2) + "]},"
                + "{\"type\":\"MIXED\",\"parentIndex\":0,\"lines\":[" + line(1, qtyLine1) + "," + line(2, qtyLine2) + "]}]";
    }

    private static String line(int poLineNo, int qty) {
        return "{\"poLineNo\":" + poLineNo + ",\"qty\":" + qty + "}";
    }

    private ResultActions createShipment(String user, String poNo, String packages) throws Exception {
        return mockMvc.perform(post("/api/shipping/shipments").header(USER, user)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"poNo\":\"" + poNo + "\",\"shipDate\":\"2026-12-01\",\"carrier\":\"Sagawa\","
                        + "\"packages\":" + packages + "}"));
    }

    private ResultActions confirm(long id, int version) throws Exception {
        return mockMvc.perform(post("/api/shipping/shipments/" + id + "/confirm").header(USER, "supplier1")
                .contentType(MediaType.APPLICATION_JSON).content("{\"version\":" + version + "}"));
    }

    private JsonNode awaitExpectedReceipt(String poNo) throws Exception {
        await().atMost(Duration.ofSeconds(5)).until(() ->
                count("SELECT COUNT(*) FROM expected_receipt WHERE po_no = ?", poNo) >= 1);
        String body = mockMvc.perform(get("/api/receiving/expected-receipts?poNo=" + poNo).header(USER, "buyer1"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get(0);
    }

    private JsonNode json(ResultActions actions) throws Exception {
        return objectMapper.readTree(actions.andReturn().getResponse().getContentAsString());
    }

    private long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }

    /** PO with line 1 = ITM001 x qty1 and line 2 = ITM002 x qty2, submitted by buyer1 and approved by approver1. */
    private String createApprovedPo(String supplier, int qty1, int qty2) throws Exception {
        String body = """
                {"supplierCode":"%s","plantCode":"PLT001","orderDate":"2026-11-18","lines":[
                  {"itemCode":"ITM001","quantity":%d,"unitPrice":100},
                  {"itemCode":"ITM002","quantity":%d,"unitPrice":200}]}
                """.formatted(supplier, qty1, qty2);
        String poNo = json(mockMvc.perform(post("/api/purchasing/orders").header(USER, "buyer1")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())).get("poNo").asText();
        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/submit").header(USER, "buyer1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/approve").header(USER, "approver1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":1}"))
                .andExpect(status().isOk());
        return poNo;
    }
}
