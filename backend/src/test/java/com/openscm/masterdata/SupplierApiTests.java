package com.openscm.masterdata;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class SupplierApiTests {

    @Autowired
    MockMvc mockMvc;

    @Test
    void listsSeededSuppliers() throws Exception {
        mockMvc.perform(get("/api/masterdata/suppliers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].supplierCode").value("SUP001"))
                .andExpect(jsonPath("$[0].ediEnabled").value(true));
    }

    @Test
    void returns404ForUnknownSupplier() throws Exception {
        mockMvc.perform(get("/api/masterdata/suppliers/NOPE"))
                .andExpect(status().isNotFound());
    }
}
