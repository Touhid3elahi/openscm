package com.openscm.receiving;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openscm.events.AsnReceived;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** A republished or re-delivered AsnReceived must complete quietly instead of hitting the unique constraints. */
@SpringBootTest
@AutoConfigureMockMvc
class ExpectedReceiptIdempotencyTests {

    private static final String DEMO_USER_HEADER = "X-Demo-User";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ExpectedReceiptService service;

    @AfterEach
    void cleanup() {
        jdbc.execute("DELETE FROM expected_receipt_line");
        jdbc.execute("DELETE FROM expected_receipt");
    }

    @Test
    void sameEventDeliveredTwiceCreatesOneExpectedReceipt() throws Exception {
        String poNo = createApprovedPo();
        AsnReceived event = event(900_001L, poNo, "SHIP-IDEM-1");

        assertDoesNotThrow(() -> service.createFromAsn(event));
        assertDoesNotThrow(() -> service.createFromAsn(event));

        assertEquals(1, count("SELECT COUNT(*) FROM expected_receipt WHERE po_no = ?", poNo));
        assertEquals(1, count("SELECT COUNT(*) FROM expected_receipt_line er JOIN expected_receipt e "
                + "ON e.id = er.expected_receipt_id WHERE e.po_no = ?", poNo));
    }

    @Test
    void otherMessageForSameShipmentIsSkippedQuietly() throws Exception {
        String poNo = createApprovedPo();

        service.createFromAsn(event(900_002L, poNo, "SHIP-IDEM-2"));
        assertDoesNotThrow(() -> service.createFromAsn(event(900_003L, poNo, "SHIP-IDEM-2")));

        assertEquals(1, count("SELECT COUNT(*) FROM expected_receipt WHERE po_no = ?", poNo));
        assertEquals(900_002L, count("SELECT edi_message_id FROM expected_receipt WHERE po_no = ?", poNo));
    }

    private static AsnReceived event(long messageId, String poNo, String shipmentId) {
        return new AsnReceived(messageId, poNo, shipmentId, LocalDate.of(2026, 11, 20), "buyer1", Instant.now(),
                List.of(new AsnReceived.Line(1, "ITM001", new BigDecimal("2"))));
    }

    private long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }

    private String createApprovedPo() throws Exception {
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
        return poNo;
    }
}
