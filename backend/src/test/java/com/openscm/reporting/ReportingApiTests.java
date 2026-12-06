package com.openscm.reporting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Verifies every supplier metric and the summary against fixed rows inserted directly (so timestamps, dates and
 * statuses are exact). Range under test: 2026-01-01 .. 2026-01-31.
 *
 * <pre>
 * SUP001  A  2026-01-05 RECEIVED            JPY 1000.00  qty 10  req 01-20  submitted 09:00 -> approved 15:00 (6h)
 *            GR 01-18 qty 6 (on time), GR 01-22 qty 4 (late)
 *            invoices MATCHED, APPROVED_FOR_PAYMENT via release (held), REJECTED (held); ASN without exception
 *         B  2026-01-31 PARTIALLY_RECEIVED  USD  250.50  qty 5+15 no requested date, 01-30 10:00 -> 01-31 10:00 (24h)
 *            GR 02-10 qty 5 (no requested date: fill only); invoice ON_HOLD (held); ASN with 1 exception line
 *         C  2026-01-01 APPROVED            JPY  500.00  qty 10  no submitted_at (pre-V16): no lead time
 *         D  2026-01-15 DRAFT               (excluded: not issued)
 *         E  2025-12-31 RECEIVED            (excluded: before range) + ON_HOLD invoice (excluded with it)
 *         F  2026-02-01 APPROVED            (excluded: after range)
 * SUP002  G  2026-01-20 APPROVED            JPY  300.00  qty 3   08:00 -> 08:20 (20 min); nothing received/invoiced
 *         H  2026-01-21 REJECTED            (excluded: not issued)
 * </pre>
 */
@SpringBootTest
@AutoConfigureMockMvc
class ReportingApiTests {

    private static final String RANGE = "?from=2026-01-01&to=2026-01-31";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    JdbcTemplate jdbc;

    private final Map<String, Long> poIds = new HashMap<>();
    private long nextId = 990_000;

    @BeforeEach
    @AfterEach
    void cleanup() {
        jdbc.execute("DELETE FROM audit_log");
        jdbc.execute("DELETE FROM event_publication");
        jdbc.execute("DELETE FROM supplier_invoice_line");
        jdbc.execute("DELETE FROM supplier_invoice");
        jdbc.execute("DELETE FROM expected_receipt_line");
        jdbc.execute("DELETE FROM expected_receipt");
        jdbc.execute("DELETE FROM goods_receipt_line");
        jdbc.execute("DELETE FROM goods_receipt");
        jdbc.execute("DELETE FROM edi_message");
        jdbc.execute("DELETE FROM purchase_order_line");
        jdbc.execute("DELETE FROM purchase_order");
    }

    @Test
    void supplierMetricsFollowTheDocumentedDefinitions() throws Exception {
        seedOrders();

        JsonNode report = getJson("/api/reports/suppliers" + RANGE);
        assertEquals("2026-01-01", report.get("from").asText());
        assertEquals("2026-01-31", report.get("to").asText());
        assertEquals(2, report.get("suppliers").size());

        JsonNode sup1 = report.get("suppliers").get(0);
        assertEquals("SUP001", sup1.get("supplierCode").asText());
        assertEquals("Kansai Precision Parts Co.", sup1.get("supplierName").asText());
        assertEquals(3, sup1.get("poCount").asInt());
        // per currency, sorted, never summed across currencies
        assertEquals(2, sup1.get("poAmounts").size());
        assertEquals("JPY", sup1.get("poAmounts").get(0).get("currency").asText());
        assertDecimal("1500", sup1.get("poAmounts").get(0).get("amount"));
        assertEquals("USD", sup1.get("poAmounts").get(1).get("currency").asText());
        assertDecimal("250.50", sup1.get("poAmounts").get(1).get("amount"));
        // on-time: only receipts of orders with a requested date (A: 1 of 2)
        assertEquals(2, sup1.get("receiptCount").asInt());
        assertEquals(1, sup1.get("onTimeReceiptCount").asInt());
        assertDecimal("0.5", sup1.get("onTimeDeliveryRate"));
        // fill: (6 + 4 + 5) / (10 + 20 + 10)
        assertDecimal("40", sup1.get("orderedQty"));
        assertDecimal("15", sup1.get("receivedQty"));
        assertDecimal("0.375", sup1.get("fillRate"));
        // hold: release-hold + rejected + on hold = 3 of 4 (order E's invoice is outside the range)
        assertEquals(4, sup1.get("invoiceCount").asInt());
        assertEquals(3, sup1.get("heldInvoiceCount").asInt());
        assertDecimal("0.75", sup1.get("invoiceHoldRate"));
        // lead time: (6h + 24h) / 2; order C has no submitted_at
        assertEquals(2, sup1.get("approvalCount").asInt());
        assertDecimal("15.00", sup1.get("avgApprovalLeadTimeHours"));
        // ASN: 1 of 2 with an exception line
        assertEquals(2, sup1.get("asnCount").asInt());
        assertEquals(1, sup1.get("asnExceptionCount").asInt());
        assertDecimal("0.5", sup1.get("asnExceptionRate"));

        JsonNode sup2 = report.get("suppliers").get(1);
        assertEquals("SUP002", sup2.get("supplierCode").asText());
        assertEquals(1, sup2.get("poCount").asInt());
        assertDecimal("300", sup2.get("poAmounts").get(0).get("amount"));
        assertDecimal("0", sup2.get("fillRate"));
        assertDecimal("0.33", sup2.get("avgApprovalLeadTimeHours"));
        // zero denominators -> null, not 0
        assertTrue(sup2.get("onTimeDeliveryRate").isNull());
        assertTrue(sup2.get("invoiceHoldRate").isNull());
        assertTrue(sup2.get("asnExceptionRate").isNull());

        JsonNode totals = report.get("totals");
        assertTrue(totals.get("supplierCode").isNull());
        assertEquals(4, totals.get("poCount").asInt());
        assertDecimal("1800", totals.get("poAmounts").get(0).get("amount"));
        assertDecimal("250.50", totals.get("poAmounts").get(1).get("amount"));
        assertDecimal("0.5", totals.get("onTimeDeliveryRate"));
        assertDecimal("0.3488", totals.get("fillRate")); // 15 / 43, scale 4 HALF_UP
        assertDecimal("0.75", totals.get("invoiceHoldRate"));
        assertDecimal("10.11", totals.get("avgApprovalLeadTimeHours")); // (6h + 24h + 20min) / 3
        assertDecimal("0.5", totals.get("asnExceptionRate"));
    }

    @Test
    void emptyRangeReturnsNoSuppliersAndNullRates() throws Exception {
        seedOrders();

        JsonNode report = getJson("/api/reports/suppliers?from=2030-01-01&to=2030-01-31");
        assertEquals(0, report.get("suppliers").size());
        JsonNode totals = report.get("totals");
        assertEquals(0, totals.get("poCount").asInt());
        assertEquals(0, totals.get("poAmounts").size());
        for (String rate : new String[] {"onTimeDeliveryRate", "fillRate", "invoiceHoldRate",
                "avgApprovalLeadTimeHours", "asnExceptionRate"}) {
            assertTrue(totals.get(rate).isNull(), rate);
        }
    }

    @Test
    void defaultsToTheLast90Days() throws Exception {
        JsonNode report = getJson("/api/reports/suppliers");
        LocalDate to = LocalDate.parse(report.get("to").asText());
        LocalDate from = LocalDate.parse(report.get("from").asText());
        assertEquals(to.minusDays(89), from);
    }

    @Test
    void rejectsInvalidRanges() throws Exception {
        mockMvc.perform(get("/api/reports/suppliers?from=2026-02-01&to=2026-01-31"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_DATE_RANGE"));
        mockMvc.perform(get("/api/reports/suppliers?from=2020-01-01&to=2026-01-31"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_DATE_RANGE"));
        mockMvc.perform(get("/api/reports/suppliers?from=2026-13-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));
        // a single day is a valid range (both bounds inclusive)
        mockMvc.perform(get("/api/reports/suppliers?from=2026-01-31&to=2026-01-31"))
                .andExpect(status().isOk());
    }

    @Test
    void singleDayRangeIncludesOrdersOnThatDay() throws Exception {
        seedOrders();

        JsonNode report = getJson("/api/reports/suppliers?from=2026-01-31&to=2026-01-31");
        assertEquals(1, report.get("totals").get("poCount").asInt()); // order B
        assertEquals("USD", report.get("totals").get("poAmounts").get(0).get("currency").asText());
    }

    @Test
    void summaryCountsStatusesAndRecentEdiMessages() throws Exception {
        seedOrders();
        LocalDateTime now = LocalDateTime.now();
        ediMessage("OUT", "850", "GENERATED", now.minusDays(1));
        ediMessage("OUT", "850", "GENERATED", now.minusHours(2));
        ediMessage("IN", "856", "PROCESSED", now.minusDays(2));
        ediMessage("IN", "810", "FAILED", now.minusDays(29));
        ediMessage("OUT", "850", "GENERATED", now.minusDays(31)); // outside the 30-day window

        JsonNode summary = getJson("/api/reports/summary");
        Map<String, Long> orders = counts(summary.get("purchaseOrders"));
        assertEquals(Map.of("RECEIVED", 2L, "PARTIALLY_RECEIVED", 1L, "APPROVED", 3L, "DRAFT", 1L, "REJECTED", 1L),
                orders);
        Map<String, Long> invoices = counts(summary.get("invoices"));
        assertEquals(Map.of("MATCHED", 1L, "APPROVED_FOR_PAYMENT", 1L, "REJECTED", 1L, "ON_HOLD", 2L), invoices);

        Map<String, Long> edi = new HashMap<>();
        for (JsonNode c : summary.get("ediMessages")) {
            edi.put(c.get("direction").asText() + "/" + c.get("transactionSet").asText() + "/"
                    + c.get("status").asText(), c.get("count").asLong());
        }
        assertEquals(Map.of("OUT/850/GENERATED", 2L, "IN/856/PROCESSED", 1L, "IN/810/FAILED", 1L), edi);
        assertTrue(summary.hasNonNull("ediSince"));
    }

    // ---------------------------------------------------------------------------------------------------------

    private void seedOrders() {
        po("A", "SUP001", "2026-01-05", "RECEIVED", "JPY", "1000.00", "2026-01-20",
                "2026-01-05T09:00", "2026-01-05T15:00", "10");
        receipt("A", "2026-01-18", "6");
        receipt("A", "2026-01-22", "4");
        invoice("A", "SUP001", "MATCHED", null);
        invoice("A", "SUP001", "APPROVED_FOR_PAYMENT", "Price agreed by phone");
        invoice("A", "SUP001", "REJECTED", null);
        asn("A", "OK", "OK");

        po("B", "SUP001", "2026-01-31", "PARTIALLY_RECEIVED", "USD", "250.50", null,
                "2026-01-30T10:00", "2026-01-31T10:00", "5", "15");
        receipt("B", "2026-02-10", "5");
        invoice("B", "SUP001", "ON_HOLD", null);
        asn("B", "OK", "EXCEPTION");

        po("C", "SUP001", "2026-01-01", "APPROVED", "JPY", "500.00", "2026-02-01", null, "2026-01-01T12:00", "10");
        po("D", "SUP001", "2026-01-15", "DRAFT", "JPY", "9999.00", null, null, null, "1");
        po("E", "SUP001", "2025-12-31", "RECEIVED", "JPY", "7777.00", "2026-01-10",
                "2025-12-31T09:00", "2025-12-31T10:00", "1");
        receipt("E", "2026-01-05", "1");
        invoice("E", "SUP001", "ON_HOLD", null);
        po("F", "SUP001", "2026-02-01", "APPROVED", "JPY", "8888.00", null, "2026-02-01T09:00", "2026-02-01T10:00", "1");

        po("G", "SUP002", "2026-01-20", "APPROVED", "JPY", "300.00", "2026-01-25",
                "2026-01-20T08:00", "2026-01-20T08:20", "3");
        po("H", "SUP002", "2026-01-21", "REJECTED", "JPY", "100.00", null, "2026-01-21T08:00", null, "1");
    }

    private void po(String key, String supplier, String orderDate, String status, String currency, String total,
            String requestedDate, String submittedAt, String approvedAt, String... lineQtys) {
        long id = nextId++;
        poIds.put(key, id);
        jdbc.update("""
                INSERT INTO purchase_order (id, po_no, supplier_code, plant_code, order_date, status, currency,
                    total_amount, requested_delivery_date, submitted_at, approved_at, version)
                VALUES (?, ?, ?, 'PLT01', ?, ?, ?, ?, ?, ?, ?, 0)
                """, id, poNo(key), supplier, Date.valueOf(orderDate), status, currency, new BigDecimal(total),
                requestedDate == null ? null : Date.valueOf(requestedDate), timestamp(submittedAt),
                timestamp(approvedAt));
        int lineNo = 1;
        for (String qty : lineQtys) {
            jdbc.update("""
                    INSERT INTO purchase_order_line (id, po_id, line_no, item_code, quantity, unit_price, amount)
                    VALUES (?, ?, ?, 'ITEM001', ?, 1, ?)
                    """, nextId++, id, lineNo++, new BigDecimal(qty), new BigDecimal(qty));
        }
    }

    private void receipt(String poKey, String receivedDate, String qty) {
        long id = nextId++;
        jdbc.update("""
                INSERT INTO goods_receipt (id, gr_no, po_no, received_date, received_by, version)
                VALUES (?, ?, ?, ?, 'buyer1', 0)
                """, id, "GR-T" + id, poNo(poKey), Date.valueOf(receivedDate));
        jdbc.update("""
                INSERT INTO goods_receipt_line (id, gr_id, po_line_no, item_code, received_qty)
                VALUES (?, ?, 1, 'ITEM001', ?)
                """, nextId++, id, new BigDecimal(qty));
    }

    private void invoice(String poKey, String supplier, String status, String releaseComment) {
        long id = nextId++;
        jdbc.update("""
                INSERT INTO supplier_invoice (id, invoice_no, supplier_code, po_no, invoice_date, currency,
                    total_amount, status, release_comment, created_by, version)
                VALUES (?, ?, ?, ?, DATE '2026-01-25', 'JPY', 100, ?, ?, 'buyer1', 0)
                """, id, "INV-T" + id, supplier, poNo(poKey), status, releaseComment);
    }

    private void asn(String poKey, String... lineStatuses) {
        long id = nextId++;
        jdbc.update("""
                INSERT INTO expected_receipt (id, po_no, shipment_id, edi_message_id, status, version)
                VALUES (?, ?, ?, ?, 'EXPECTED', 0)
                """, id, poNo(poKey), "SHP-" + id, id);
        int lineNo = 1;
        for (String lineStatus : lineStatuses) {
            jdbc.update("""
                    INSERT INTO expected_receipt_line (id, expected_receipt_id, asn_line_no, po_line_no, item_code,
                        shipped_qty, status, exception_code)
                    VALUES (?, ?, ?, 1, 'ITEM001', 1, ?, ?)
                    """, nextId++, id, lineNo++, lineStatus,
                    "EXCEPTION".equals(lineStatus) ? "QTY_EXCEEDS_REMAINING" : null);
        }
    }

    private void ediMessage(String direction, String transactionSet, String status, LocalDateTime createdAt) {
        jdbc.update("""
                INSERT INTO edi_message (id, direction, transaction_set, status, payload, created_at)
                VALUES (?, ?, ?, ?, 'ISA*', ?)
                """, nextId++, direction, transactionSet, status, Timestamp.valueOf(createdAt));
    }

    private static String poNo(String key) {
        return "PO-RPT-" + key;
    }

    private static Timestamp timestamp(String isoDateTime) {
        return isoDateTime == null ? null : Timestamp.valueOf(LocalDateTime.parse(isoDateTime));
    }

    private JsonNode getJson(String url) throws Exception {
        String body = mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body);
    }

    private static Map<String, Long> counts(JsonNode statusCounts) {
        Map<String, Long> result = new HashMap<>();
        statusCounts.forEach(c -> result.put(c.get("status").asText(), c.get("count").asLong()));
        return result;
    }

    private static void assertDecimal(String expected, JsonNode actual) {
        assertTrue(actual != null && actual.isNumber(), "expected a number but was " + actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual.decimalValue()),
                "expected " + expected + " but was " + actual);
    }
}
