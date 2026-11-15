package com.openscm.purchasing;

import static org.hamcrest.Matchers.comparesEqualTo;
import static org.hamcrest.Matchers.matchesPattern;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PurchaseOrderApiTests {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void createsPurchaseOrderAndCalculatesTotalsServerSide() throws Exception {
        String body = """
                {
                  "supplierCode": "SUP001",
                  "plantCode": "PLT001",
                  "orderDate": "2026-11-16",
                  "totalAmount": 1,
                  "lines": [
                    {
                      "itemCode": "ITM001",
                      "quantity": 10,
                      "unitPrice": 125.50,
                      "amount": 1,
                      "deliveryDate": "2026-11-25"
                    },
                    {
                      "itemCode": "ITM002",
                      "quantity": 3,
                      "unitPrice": 200,
                      "deliveryDate": "2026-11-30"
                    }
                  ]
                }
                """;

        String response = mockMvc.perform(post("/api/purchasing/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.poNo", matchesPattern("PO-\\d{4}-\\d{6}")))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.currency").value("JPY"))
                .andExpect(jsonPath("$.totalAmount", comparesEqualTo(1855.0)))
                .andExpect(jsonPath("$.lines.length()").value(2))
                .andExpect(jsonPath("$.lines[0].lineNo").value(1))
                .andExpect(jsonPath("$.lines[0].amount", comparesEqualTo(1255.0)))
                .andExpect(jsonPath("$.lines[1].lineNo").value(2))
                .andExpect(jsonPath("$.lines[1].amount", comparesEqualTo(600.0)))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String poNo = objectMapper.readTree(response).get("poNo").asText();

        mockMvc.perform(get("/api/purchasing/orders/" + poNo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.poNo").value(poNo))
                .andExpect(jsonPath("$.lines.length()").value(2));
    }

    @Test
    void updatesDraftAndReturns409WhenUpdatingOrSubmittingNonDraft() throws Exception {
        String createBody = """
                {
                  "supplierCode": "SUP001",
                  "plantCode": "PLT001",
                  "orderDate": "2026-11-16",
                  "currency": "USD",
                  "lines": [
                    { "itemCode": "ITM001", "quantity": 2, "unitPrice": 50 }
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

        String updateBody = """
                {
                  "supplierCode": "SUP001",
                  "plantCode": "PLT002",
                  "orderDate": "2026-11-17",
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
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.totalAmount", comparesEqualTo(1500.0)))
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.lines[0].itemCode").value("ITM003"));

        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/submit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"));

        mockMvc.perform(put("/api/purchasing/orders/" + poNo)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/purchasing/orders/" + poNo + "/submit"))
                .andExpect(status().isConflict());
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
    }

    @Test
    void filtersPurchaseOrdersBySupplierStatusAndDateRange() throws Exception {
        String po1 = createPo("SUP001", "PLT001", "2026-11-10");
        String po2 = createPo("SUP002", "PLT001", "2026-11-20");
        mockMvc.perform(post("/api/purchasing/orders/" + po2 + "/submit"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/purchasing/orders").param("supplierCode", "SUP001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].poNo").value(po1));

        mockMvc.perform(get("/api/purchasing/orders").param("status", "SUBMITTED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].poNo").value(po2));

        mockMvc.perform(get("/api/purchasing/orders")
                        .param("orderDateFrom", "2026-11-15")
                        .param("orderDateTo", "2026-11-25"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].poNo").value(po2));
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
