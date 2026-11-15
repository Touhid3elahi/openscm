package com.openscm.masterdata;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
class ItemApiTests {

    @Autowired
    MockMvc mockMvc;

    @Test
    void listsSeededItems() throws Exception {
        mockMvc.perform(get("/api/masterdata/items"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[0].itemCode").value("ITM001"))
                .andExpect(jsonPath("$[0].packagingType").value("SINGLE"))
                .andExpect(jsonPath("$[0].active").value(true));
    }

    @Test
    void searchesItemsByCodeOrName() throws Exception {
        mockMvc.perform(get("/api/masterdata/items").param("q", "bracket"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].itemCode").value("ITM002"));

        mockMvc.perform(get("/api/masterdata/items").param("q", "ITM004"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].packagingType").value("MIXED"));
    }

    @Test
    void getsItemByCodeAndReturns404WhenMissing() throws Exception {
        mockMvc.perform(get("/api/masterdata/items/ITM001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itemCode").value("ITM001"));

        mockMvc.perform(get("/api/masterdata/items/NOPE"))
                .andExpect(status().isNotFound());
    }

    @Test
    void createsAndUpdatesItem() throws Exception {
        mockMvc.perform(post("/api/masterdata/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "itemCode": "ITM099",
                                  "name": "Steel Washer M8",
                                  "unitOfMeasure": "PCS",
                                  "packagingType": "MASTER",
                                  "active": true
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.itemCode").value("ITM099"))
                .andExpect(jsonPath("$.packagingType").value("MASTER"));

        mockMvc.perform(put("/api/masterdata/items/ITM099")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Steel Washer M8 Updated",
                                  "unitOfMeasure": "BOX",
                                  "packagingType": "MIXED",
                                  "active": false
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Steel Washer M8 Updated"))
                .andExpect(jsonPath("$.unitOfMeasure").value("BOX"))
                .andExpect(jsonPath("$.packagingType").value("MIXED"))
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void returns409OnDuplicateItemCode() throws Exception {
        mockMvc.perform(post("/api/masterdata/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "itemCode": "ITM001",
                                  "name": "Duplicate Bolt",
                                  "unitOfMeasure": "PCS",
                                  "packagingType": "SINGLE",
                                  "active": true
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ITM001"));
    }

    @Test
    void returns400WithFieldErrorsOnInvalidItem() throws Exception {
        mockMvc.perform(post("/api/masterdata/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "itemCode": "",
                                  "name": "",
                                  "unitOfMeasure": "",
                                  "packagingType": null
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.itemCode").exists())
                .andExpect(jsonPath("$.fieldErrors.name").exists())
                .andExpect(jsonPath("$.fieldErrors.unitOfMeasure").exists())
                .andExpect(jsonPath("$.fieldErrors.packagingType").exists());
    }
}
