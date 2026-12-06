package com.openscm.purchasing;

import static org.hamcrest.Matchers.comparesEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class PurchaseOrderApiTests {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    ApplicationEvents events;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void createsPurchaseOrderCalculatesCurrencyScaledTotalsAndPublishesEvent() throws Exception {
        String body = """
                {
                  "supplierCode": "SUP001",
                  "plantCode": "PLT001",
                  "orderDate": "2026-11-16",
                  "requestedDeliveryDate": "2026-12-01",
                  "remarks": "Urgent replenishment",
                  "totalAmount": 1,
                  "lines": [
                    {
                      "itemCode": "ITM001",
                      "quantity": 10,
                      "unitPrice": 125.55,
                      "amount": 1,
                      "deliveryDate": "2026-11-25"
                    },
                    {
                      "itemCode": "ITM002",
                      "quantity": 3,
                      "unitPrice": 200.40,
                      "deliveryDate": "2026-11-30"
                    }
                  ]
                }
                """;

        // JPY scale=0: line1 = 10*125.55 = 1255.5 -> 1256; line2 = 3*200.40 = 601.2 -> 601; total = 1857
        String response = mockMvc.perform(post("/api/purchasing/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.poNo", matchesPattern("PO-\\d{4}-\\d{6}")))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.currency").value("JPY"))
                .andExpect(jsonPath("$.requestedDeliveryDate").value("2026-12-01"))
                .andExpect(jsonPath("$.remarks").value("Urgent replenishment"))
                .andExpect(jsonPath("$.createdBy").value("system"))
                .andExpect(jsonPath("$.updatedBy").value("system"))
                .andExpect(jsonPath("$.totalAmount", comparesEqualTo(1857)))
                .andExpect(jsonPath("$.lines.length()").value(2))
                .andExpect(jsonPath("$.lines[0].lineNo").value(1))
                .andExpect(jsonPath("$.lines[0].amount", comparesEqualTo(1256)))
                .andExpect(jsonPath("$.lines[1].lineNo").value(2))
                .andExpect(jsonPath("$.lines[1].amount", comparesEqualTo(601)))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode createdNode = objectMapper.readTree(response);
        String poNo = createdNode.get("poNo").asText();
        long poId = createdNode.get("id").asLong();

        var createdEvents = events.stream(PurchaseOrderCreated.class).toList();
        assertEquals(1, createdEvents.size());
        assertEquals(poId, createdEvents.get(0).poId());
        assertEquals(poNo, createdEvents.get(0).poNo());
        assertEquals("system", createdEvents.get(0).actor());
        assertNotNull(createdEvents.get(0).occurredAt());

        mockMvc.perform(get("/api/purchasing/orders/" + poNo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.poNo").value(poNo))
                .andExpect(jsonPath("$.remarks").value("Urgent replenishment"))
                .andExpect(jsonPath("$.lines.length()").value(2));
    }

    @Test
    void updatesDraftHandlesOptimisticLockingAndPublishesEvents() throws Exception {
        String createBody = """
                {
                  "supplierCode": "SUP001",
                  "plantCode": "PLT001",
                  "orderDate": "2026-11-16",
                  "currency": "USD",
                  "lines": [
                    { "itemCode": "ITM001", "quantity": 2, "unitPrice": 50.125 }
                  ]
                }
                """;

        String createdJson = mockMvc.perform(post("/api/purchasing/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount", comparesEqualTo(100.25)))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String poNo = objectMapper.readTree(createdJson).get("poNo").asText();

        String staleUpdateBody = """
                {
                  "version": 99,
                  "supplierCode": "SUP001",
                  "plantCode": "PLT002",
                  "orderDate": "2026-11-17",
                  "currency": "USD",
                  "lines": [
                    { "itemCode": "ITM003", "quantity": 5, "unitPrice": 300 }
                  ]
                }
                """;

        mockMvc.perform(put("/api/purchasing/orders/" + poNo)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(staleUpdateBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").exists());

        String updateBody = """
                {
                  "version": 0,
                  "supplierCode": "SUP001",
                  "plantCode": "PLT002",
                  "orderDate": "2026-11-17",
                  "requestedDeliveryDate": "2026-12-05",
                  "remarks": "Updated remarks",
                  "currency": "JPY",
                  "lines": [
                    { "itemCode": "ITM003", "quantity": 5, "unitPrice": 300 }
                  ]
                }
                """;

        mockMvc.perform(put("/api/purchasing/orders/" + poNo)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plantCode").value("PLT002"))
                .andExpect(jsonPath("$.currency").value("JPY"))
                .andExpect(jsonPath("$.remarks").value("Updated remarks"))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.totalAmount", comparesEqualTo(1500)))
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.lines[0].itemCode").value("ITM003"));

        assertEquals(1, events.stream(PurchaseOrderUpdated.class).count());

        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 0 }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 1 }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.version").value(2));

        assertEquals(1, events.stream(PurchaseOrderSubmitted.class).count());

        mockMvc.perform(put("/api/purchasing/orders/" + poNo)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "version": 2,
                                  "supplierCode": "SUP001",
                                  "plantCode": "PLT002",
                                  "orderDate": "2026-11-17",
                                  "currency": "JPY",
                                  "lines": [
                                    { "itemCode": "ITM003", "quantity": 5, "unitPrice": 300 }
                                  ]
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 2 }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void returns400ForUnknownOrInactiveMasterdata() throws Exception {
        String unknownItemBody = """
                {
                  "supplierCode": "SUP001",
                  "plantCode": "PLT001",
                  "orderDate": "2026-11-16",
                  "lines": [
                    { "itemCode": "ITM999", "quantity": 1, "unitPrice": 100 }
                  ]
                }
                """;

        mockMvc.perform(post("/api/purchasing/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(unknownItemBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['lines[0].itemCode']").exists());

        String inactiveItemBody = """
                {
                  "supplierCode": "SUP001",
                  "plantCode": "PLT001",
                  "orderDate": "2026-11-16",
                  "lines": [
                    { "itemCode": "ITM005", "quantity": 1, "unitPrice": 100 }
                  ]
                }
                """;

        mockMvc.perform(post("/api/purchasing/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(inactiveItemBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['lines[0].itemCode']").exists());

        jdbcTemplate.update("UPDATE supplier SET active = 0 WHERE supplier_code = 'SUP002'");
        String inactiveSupplierBody = """
                {
                  "supplierCode": "SUP002",
                  "plantCode": "PLT001",
                  "orderDate": "2026-11-16",
                  "lines": [
                    { "itemCode": "ITM001", "quantity": 1, "unitPrice": 100 }
                  ]
                }
                """;

        mockMvc.perform(post("/api/purchasing/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(inactiveSupplierBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.supplierCode").exists());
    }

    @Test
    void filtersPurchaseOrdersBySupplierStatusAndDateRange() throws Exception {
        // Other (non-transactional) test classes may leave committed orders behind, so compare against a baseline.
        long supplierBefore = total("supplierCode", "SUP001");
        long submittedBefore = total("status", "SUBMITTED");
        long rangeBefore = total("orderDateFrom", "2026-11-15", "orderDateTo", "2026-11-25");

        String po1 = createPo("SUP001", "PLT001", "2026-11-10");
        String po2 = createPo("SUP002", "PLT001", "2026-11-20");
        mockMvc.perform(post("/api/purchasing/orders/" + po2 + "/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "version": 0 }
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/purchasing/orders").param("supplierCode", "SUP001").param("size", "200"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(supplierBefore + 1))
                .andExpect(jsonPath("$.content[*].poNo", hasItem(po1)))
                .andExpect(jsonPath("$.content[*].poNo", not(hasItem(po2))));

        mockMvc.perform(get("/api/purchasing/orders").param("status", "SUBMITTED").param("size", "200"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(submittedBefore + 1))
                .andExpect(jsonPath("$.content[*].poNo", hasItem(po2)))
                .andExpect(jsonPath("$.content[*].poNo", not(hasItem(po1))));

        mockMvc.perform(get("/api/purchasing/orders")
                        .param("orderDateFrom", "2026-11-15")
                        .param("orderDateTo", "2026-11-25")
                        .param("size", "200"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(rangeBefore + 1))
                .andExpect(jsonPath("$.content[*].poNo", hasItem(po2)))
                .andExpect(jsonPath("$.content[*].poNo", not(hasItem(po1))));
    }

    private long total(String... params) throws Exception {
        var request = get("/api/purchasing/orders");
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        String json = mockMvc.perform(request).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
        return objectMapper.readTree(json).get("totalElements").asLong();
    }

    private String createPo(String supplierCode, String plantCode, String orderDate) throws Exception {
        String body = """
                {
                  "supplierCode": "%s",
                  "plantCode": "%s",
                  "orderDate": "%s",
                  "lines": [
                    { "itemCode": "ITM001", "quantity": 1, "unitPrice": 100 }
                  ]
                }
                """.formatted(supplierCode, plantCode, orderDate);

        String json = mockMvc.perform(post("/api/purchasing/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode node = objectMapper.readTree(json);
        return node.get("poNo").asText();
    }
}
