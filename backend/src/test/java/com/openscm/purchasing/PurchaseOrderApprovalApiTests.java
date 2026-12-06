package com.openscm.purchasing;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Exercises the approve/reject/reopen workflow using the "dev" profile's {@code X-Demo-User}
 * header to select the actor (see com.openscm.identity.DevHeaderCurrentUserProvider) - the same
 * mechanism the frontend demo user switcher uses.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class PurchaseOrderApprovalApiTests {

    private static final String DEMO_USER_HEADER = "X-Demo-User";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    ApplicationEvents events;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void approvesSubmittedOrderAndPublishesEvent() throws Exception {
        String poNo = createDraftPo("buyer1");
        submit(poNo, 0, "buyer1");

        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/approve")
                        .header(DEMO_USER_HEADER, "approver1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 1, "comment": "Looks good" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.approvedBy").value("approver1"))
                .andExpect(jsonPath("$.approvedAt").exists());

        var approvedEvents = events.stream(PurchaseOrderApproved.class).toList();
        assertEquals(1, approvedEvents.size());
        assertEquals(poNo, approvedEvents.get(0).poNo());
        assertEquals("approver1", approvedEvents.get(0).actor());
        assertEquals("Looks good", approvedEvents.get(0).comment());
        assertNotNull(approvedEvents.get(0).occurredAt());
        // submitted_at feeds the approval lead time of the supplier report
        assertNotNull(submittedAt(poNo));
    }

    @Test
    void rejectsSubmittedOrderRequiresCommentAndPublishesEvent() throws Exception {
        String poNo = createDraftPo("buyer1");
        submit(poNo, 0, "buyer1");

        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/reject")
                        .header(DEMO_USER_HEADER, "approver1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 1 }
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/reject")
                        .header(DEMO_USER_HEADER, "approver1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 1, "comment": "Wrong unit price" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.rejectionReason").value("Wrong unit price"));

        var rejectedEvents = events.stream(PurchaseOrderRejected.class).toList();
        assertEquals(1, rejectedEvents.size());
        assertEquals("Wrong unit price", rejectedEvents.get(0).comment());
        assertEquals("approver1", rejectedEvents.get(0).actor());
    }

    @Test
    void reopensRejectedOrderBackToDraftAndClearsApprovalFields() throws Exception {
        String poNo = createDraftPo("buyer1");
        submit(poNo, 0, "buyer1");
        reject(poNo, 1, "Needs revision", "approver1");

        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/reopen")
                        .header(DEMO_USER_HEADER, "buyer1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 2 }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.version").value(3))
                .andExpect(jsonPath("$.rejectionReason").value(nullValue()))
                .andExpect(jsonPath("$.approvedBy").value(nullValue()));

        assertEquals(1, events.stream(PurchaseOrderReopened.class).count());
        assertNull(submittedAt(poNo));
    }

    private java.sql.Timestamp submittedAt(String poNo) {
        return jdbcTemplate.queryForObject(
                "SELECT submitted_at FROM purchase_order WHERE po_no = ?", java.sql.Timestamp.class, poNo);
    }

    @Test
    void rejectsSelfApprovalAndSelfRejection() throws Exception {
        String poNo = createDraftPo("buyer1");
        submit(poNo, 0, "buyer1");

        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/approve")
                        .header(DEMO_USER_HEADER, "buyer1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 1 }
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/reject")
                        .header(DEMO_USER_HEADER, "buyer1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 1, "comment": "self reject" }
                                """))
                .andExpect(status().isForbidden());

        assertEquals(0, events.stream(PurchaseOrderApproved.class).count());
        assertEquals(0, events.stream(PurchaseOrderRejected.class).count());
    }

    @Test
    void rejectsInvalidStateTransitionsWith409() throws Exception {
        String draftPoNo = createDraftPo("buyer1");

        // DRAFT cannot be approved/rejected directly.
        mockMvc.perform(post("/api/purchasing/orders/" + draftPoNo + "/approve")
                        .header(DEMO_USER_HEADER, "approver1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 0 }
                                """))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/purchasing/orders/" + draftPoNo + "/reject")
                        .header(DEMO_USER_HEADER, "approver1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 0, "comment": "no" }
                                """))
                .andExpect(status().isConflict());

        // SUBMITTED cannot be reopened directly.
        String submittedPoNo = createDraftPo("buyer1");
        submit(submittedPoNo, 0, "buyer1");
        mockMvc.perform(post("/api/purchasing/orders/" + submittedPoNo + "/reopen")
                        .header(DEMO_USER_HEADER, "buyer1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 1 }
                                """))
                .andExpect(status().isConflict());

        // APPROVED cannot be approved/rejected/reopened again.
        approve(submittedPoNo, 1, null, "approver1");
        mockMvc.perform(post("/api/purchasing/orders/" + submittedPoNo + "/approve")
                        .header(DEMO_USER_HEADER, "approver1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 2 }
                                """))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/purchasing/orders/" + submittedPoNo + "/reopen")
                        .header(DEMO_USER_HEADER, "buyer1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 2 }
                                """))
                .andExpect(status().isConflict());
    }

    @Test
    void approveHandlesOptimisticLockingConflict() throws Exception {
        String poNo = createDraftPo("buyer1");
        submit(poNo, 0, "buyer1");

        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/approve")
                        .header(DEMO_USER_HEADER, "approver1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 99 }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        assertEquals(0, events.stream(PurchaseOrderApproved.class).count());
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

        JsonNode node = objectMapper.readTree(createdJson);
        return node.get("poNo").asText();
    }

    private void submit(String poNo, int version, String actor) throws Exception {
        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/submit")
                        .header(DEMO_USER_HEADER, actor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"version\": " + version + " }"))
                .andExpect(status().isOk());
    }

    private void approve(String poNo, int version, String comment, String actor) throws Exception {
        String body = comment == null
                ? "{ \"version\": " + version + " }"
                : "{ \"version\": " + version + ", \"comment\": \"" + comment + "\" }";
        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/approve")
                        .header(DEMO_USER_HEADER, actor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
    }

    private void reject(String poNo, int version, String comment, String actor) throws Exception {
        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/reject")
                        .header(DEMO_USER_HEADER, actor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"version\": " + version + ", \"comment\": \"" + comment + "\" }"))
                .andExpect(status().isOk());
    }
}
