package com.openscm.invoice;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openscm.events.InvoiceReceivedViaEdi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** A republished or re-delivered InvoiceReceivedViaEdi must complete quietly and never create a second invoice. */
@SpringBootTest
@AutoConfigureMockMvc
class EdiInvoiceIdempotencyTests {

    private static final String DEMO_USER_HEADER = "X-Demo-User";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    InvoiceService service;

    @AfterEach
    void cleanup() {
        jdbc.execute("DELETE FROM supplier_invoice_line");
        jdbc.execute("DELETE FROM supplier_invoice");
    }

    @Test
    void sameEventDeliveredTwiceCreatesOneInvoice() throws Exception {
        String poNo = createReceivedPo();
        InvoiceReceivedViaEdi event = event(910_001L, poNo, "INV-IDEM-1");

        assertDoesNotThrow(() -> service.createFromEdi(event));
        assertDoesNotThrow(() -> service.createFromEdi(event));

        assertEquals(1, count("SELECT COUNT(*) FROM supplier_invoice WHERE po_no = ?", poNo));
        assertEquals("EDI", jdbc.queryForObject(
                "SELECT source FROM supplier_invoice WHERE edi_message_id = 910001", String.class));
        assertEquals("MATCHED", jdbc.queryForObject(
                "SELECT status FROM supplier_invoice WHERE edi_message_id = 910001", String.class));
    }

    @Test
    void domainFailureIsReportedInsteadOfThrown() throws Exception {
        String poNo = createReceivedPo();
        service.createFromEdi(event(910_002L, poNo, "INV-IDEM-2"));

        // Another message with the same supplier invoice number (e.g. a manual invoice won the race).
        assertDoesNotThrow(() -> service.createFromEdi(event(910_003L, poNo, "INV-IDEM-2")));

        assertEquals(1, count("SELECT COUNT(*) FROM supplier_invoice WHERE po_no = ?", poNo));
        await().atMost(Duration.ofSeconds(15)).until(() -> count(
                "SELECT COUNT(*) FROM audit_log WHERE entity_type = 'EDI_MESSAGE' AND entity_key = '910003' "
                        + "AND event_type = 'EdiInvoiceFailed'") == 1);
    }

    private static InvoiceReceivedViaEdi event(long messageId, String poNo, String invoiceNo) {
        return new InvoiceReceivedViaEdi(messageId, invoiceNo, "SUP001", poNo, LocalDate.of(2026, 11, 25), "JPY",
                new BigDecimal("1000"), "buyer1", Instant.now(),
                List.of(new InvoiceReceivedViaEdi.Line(1, new BigDecimal("10"), new BigDecimal("100"))));
    }

    private long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }

    private String createReceivedPo() throws Exception {
        String body = """
                {"supplierCode":"SUP001","plantCode":"PLT001","orderDate":"2026-11-18","lines":[
                  {"itemCode":"ITM001","quantity":10,"unitPrice":100}]}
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
        mockMvc.perform(post("/api/receiving/receipts")
                        .header(DEMO_USER_HEADER, "buyer1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"poNo":"%s","receivedDate":"2026-11-24","lines":[{"poLineNo":1,"receivedQty":10}]}
                                """.formatted(poNo)))
                .andExpect(status().isCreated());
        await().atMost(Duration.ofSeconds(15)).until(() -> "RECEIVED".equals(jdbc.queryForObject(
                "SELECT status FROM purchase_order WHERE po_no = ?", String.class, poNo)));
        return poNo;
    }
}
