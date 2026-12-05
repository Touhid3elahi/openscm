package com.openscm.audit;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.test.EnableScenarios;
import org.springframework.modulith.test.Scenario;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@EnableScenarios
class AuditLogApiTests {

    private static final String DEMO_USER_HEADER = "X-Demo-User";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    AuditLogMapper auditLogMapper;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanup() {
        jdbcTemplate.execute("DELETE FROM audit_log");
        jdbcTemplate.execute("DELETE FROM event_publication");
        jdbcTemplate.execute("DELETE FROM purchase_order_line");
        jdbcTemplate.execute("DELETE FROM purchase_order");
    }

    @Test
    void recordsAuditRowOnCreateUpdateSubmitAndSupportsPagingAndFilter() throws Exception {
        String createBody = """
                {
                  "supplierCode": "SUP001",
                  "plantCode": "PLT001",
                  "orderDate": "2026-11-18",
                  "lines": [
                    { "itemCode": "ITM001", "quantity": 2, "unitPrice": 100 }
                  ]
                }
                """;

        String createdJson = mockMvc.perform(post("/api/purchasing/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String poNo = objectMapper.readTree(createdJson).get("poNo").asText();

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertEquals(1, auditLogMapper.countAll("PURCHASE_ORDER", poNo)));

        String updateBody = """
                {
                  "version": 0,
                  "supplierCode": "SUP001",
                  "plantCode": "PLT002",
                  "orderDate": "2026-11-18",
                  "remarks": "Audit test update",
                  "lines": [
                    { "itemCode": "ITM001", "quantity": 3, "unitPrice": 100 }
                  ]
                }
                """;

        mockMvc.perform(put("/api/purchasing/orders/" + poNo)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody))
                .andExpect(status().isOk());

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertEquals(2, auditLogMapper.countAll("PURCHASE_ORDER", poNo)));

        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 1 }
                                """))
                .andExpect(status().isOk());

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertEquals(3, auditLogMapper.countAll("PURCHASE_ORDER", poNo)));

        // Page 0, size 2 -> newest first: PurchaseOrderSubmitted, PurchaseOrderUpdated
        mockMvc.perform(get("/api/audit/logs")
                        .param("entityType", "PURCHASE_ORDER")
                        .param("entityKey", poNo)
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].eventType").value("PurchaseOrderSubmitted"))
                .andExpect(jsonPath("$.content[0].actor").value("system"))
                .andExpect(jsonPath("$.content[0].entityKey").value(poNo))
                .andExpect(jsonPath("$.content[1].eventType").value("PurchaseOrderUpdated"));

        // Page 1, size 2 -> PurchaseOrderCreated
        mockMvc.perform(get("/api/audit/logs")
                        .param("entityType", "PURCHASE_ORDER")
                        .param("entityKey", poNo)
                        .param("page", "1")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].eventType").value("PurchaseOrderCreated"));
    }

    @Test
    void doesNotRecordAuditRowWhenCreateRollsBackOnValidationFailure() throws Exception {
        long before = auditLogMapper.countAll("PURCHASE_ORDER", null);

        String invalidBody = """
                {
                  "supplierCode": "SUP001",
                  "plantCode": "PLT001",
                  "orderDate": "2026-11-18",
                  "lines": [
                    { "itemCode": "UNKNOWN_ITEM", "quantity": 1, "unitPrice": 100 }
                  ]
                }
                """;

        mockMvc.perform(post("/api/purchasing/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBody))
                .andExpect(status().isBadRequest());

        Thread.sleep(300);
        assertEquals(before, auditLogMapper.countAll("PURCHASE_ORDER", null));
    }

    @Test
    void submittingPurchaseOrderEventuallyProducesSubmittedAuditRow(Scenario scenario) throws Exception {
        String poNo = createDraftPo();

        scenario.stimulate(() -> submitDraftPo(poNo))
                .andWaitForStateChange(
                        () -> auditLogMapper.findAll("PURCHASE_ORDER", poNo, 10, 0),
                        rows -> rows.stream().anyMatch(row -> "PurchaseOrderSubmitted".equals(row.eventType())))
                .andVerify(rows -> assertEquals(1, rows.stream()
                        .filter(row -> "PurchaseOrderSubmitted".equals(row.eventType()))
                        .count()));
    }

    @Test
    void recordsAuditRowsForApproveRejectAndReopen() throws Exception {
        String approvedPoNo = createDraftPo("buyer1");
        submitDraftPo(approvedPoNo, "buyer1");
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertEquals(2, auditLogMapper.countAll("PURCHASE_ORDER", approvedPoNo)));

        mockMvc.perform(post("/api/purchasing/orders/" + approvedPoNo + "/approve")
                        .header(DEMO_USER_HEADER, "approver1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 1 }
                                """))
                .andExpect(status().isOk());

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertEquals(3, auditLogMapper.countAll("PURCHASE_ORDER", approvedPoNo)));
        assertEquals(1, auditLogMapper.findAll("PURCHASE_ORDER", approvedPoNo, 10, 0).stream()
                .filter(row -> "PurchaseOrderApproved".equals(row.eventType()))
                .count());

        String rejectedPoNo = createDraftPo("buyer1");
        submitDraftPo(rejectedPoNo, "buyer1");

        mockMvc.perform(post("/api/purchasing/orders/" + rejectedPoNo + "/reject")
                        .header(DEMO_USER_HEADER, "approver1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 1, "comment": "fix pricing" }
                                """))
                .andExpect(status().isOk());

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertEquals(3, auditLogMapper.countAll("PURCHASE_ORDER", rejectedPoNo)));

        mockMvc.perform(post("/api/purchasing/orders/" + rejectedPoNo + "/reopen")
                        .header(DEMO_USER_HEADER, "buyer1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 2 }
                                """))
                .andExpect(status().isOk());

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertEquals(4, auditLogMapper.countAll("PURCHASE_ORDER", rejectedPoNo)));
        var rejectedPoRows = auditLogMapper.findAll("PURCHASE_ORDER", rejectedPoNo, 10, 0);
        assertEquals(1, rejectedPoRows.stream().filter(row -> "PurchaseOrderRejected".equals(row.eventType())).count());
        assertEquals(1, rejectedPoRows.stream().filter(row -> "PurchaseOrderReopened".equals(row.eventType())).count());
    }

    private String createDraftPo() throws Exception {
        String createBody = """
                {
                  "supplierCode": "SUP001",
                  "plantCode": "PLT001",
                  "orderDate": "2026-11-18",
                  "lines": [
                    { "itemCode": "ITM001", "quantity": 1, "unitPrice": 100 }
                  ]
                }
                """;

        String createdJson = mockMvc.perform(post("/api/purchasing/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return objectMapper.readTree(createdJson).get("poNo").asText();
    }

    private String createDraftPo(String actor) throws Exception {
        String createBody = """
                {
                  "supplierCode": "SUP001",
                  "plantCode": "PLT001",
                  "orderDate": "2026-11-18",
                  "lines": [
                    { "itemCode": "ITM001", "quantity": 1, "unitPrice": 100 }
                  ]
                }
                """;

        String createdJson = mockMvc.perform(post("/api/purchasing/orders")
                        .header(DEMO_USER_HEADER, actor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return objectMapper.readTree(createdJson).get("poNo").asText();
    }

    private void submitDraftPo(String poNo) {
        try {
            mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/submit")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    { "version": 0 }
                                    """))
                    .andExpect(status().isOk());
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }
    }

    private void submitDraftPo(String poNo, String actor) {
        try {
            mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/submit")
                            .header(DEMO_USER_HEADER, actor)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    { "version": 0 }
                                    """))
                    .andExpect(status().isOk());
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }
    }
}
