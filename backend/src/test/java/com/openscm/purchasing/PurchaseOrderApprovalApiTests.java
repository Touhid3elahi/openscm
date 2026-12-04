package com.openscm.purchasing;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openscm.testsupport.CurrentUserTestConfig;
import com.openscm.testsupport.MutableCurrentUserProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
@Import(CurrentUserTestConfig.class)
class PurchaseOrderApprovalApiTests {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    ApplicationEvents events;

    @Autowired
    MutableCurrentUserProvider currentUser;

    @Test
    void approvesSubmittedOrderAndPublishesEvent() throws Exception {
        currentUser.actAs("buyer1");
        String poNo = createDraftPo();
        submit(poNo, 0);

        currentUser.actAs("approver1");
        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/approve")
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
    }

    @Test
    void rejectsSubmittedOrderRequiresCommentAndPublishesEvent() throws Exception {
        currentUser.actAs("buyer1");
        String poNo = createDraftPo();
        submit(poNo, 0);

        currentUser.actAs("approver1");
        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 1 }
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/reject")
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
        currentUser.actAs("buyer1");
        String poNo = createDraftPo();
        submit(poNo, 0);

        currentUser.actAs("approver1");
        reject(poNo, 1, "Needs revision");

        currentUser.actAs("buyer1");
        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/reopen")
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
    }

    @Test
    void rejectsSelfApprovalAndSelfRejection() throws Exception {
        currentUser.actAs("buyer1");
        String poNo = createDraftPo();
        submit(poNo, 0);

        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 1 }
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/reject")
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
        currentUser.actAs("buyer1");
        String draftPoNo = createDraftPo();

        currentUser.actAs("approver1");
        // DRAFT cannot be approved/rejected directly.
        mockMvc.perform(post("/api/purchasing/orders/" + draftPoNo + "/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 0 }
                                """))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/purchasing/orders/" + draftPoNo + "/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 0, "comment": "no" }
                                """))
                .andExpect(status().isConflict());

        // SUBMITTED cannot be reopened directly.
        currentUser.actAs("buyer1");
        String submittedPoNo = createDraftPo();
        submit(submittedPoNo, 0);
        mockMvc.perform(post("/api/purchasing/orders/" + submittedPoNo + "/reopen")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 1 }
                                """))
                .andExpect(status().isConflict());

        // APPROVED cannot be approved/rejected/reopened again.
        currentUser.actAs("approver1");
        approve(submittedPoNo, 1, null);
        mockMvc.perform(post("/api/purchasing/orders/" + submittedPoNo + "/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 2 }
                                """))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/purchasing/orders/" + submittedPoNo + "/reopen")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 2 }
                                """))
                .andExpect(status().isConflict());
    }

    @Test
    void approveHandlesOptimisticLockingConflict() throws Exception {
        currentUser.actAs("buyer1");
        String poNo = createDraftPo();
        submit(poNo, 0);

        currentUser.actAs("approver1");
        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 99 }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        assertEquals(0, events.stream(PurchaseOrderApproved.class).count());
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

        JsonNode node = objectMapper.readTree(createdJson);
        return node.get("poNo").asText();
    }

    private void submit(String poNo, int version) throws Exception {
        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"version\": " + version + " }"))
                .andExpect(status().isOk());
    }

    private void approve(String poNo, int version, String comment) throws Exception {
        String body = comment == null
                ? "{ \"version\": " + version + " }"
                : "{ \"version\": " + version + ", \"comment\": \"" + comment + "\" }";
        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
    }

    private void reject(String poNo, int version, String comment) throws Exception {
        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"version\": " + version + ", \"comment\": \"" + comment + "\" }"))
                .andExpect(status().isOk());
    }
}
