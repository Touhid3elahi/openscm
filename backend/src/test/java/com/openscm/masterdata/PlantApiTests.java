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
class PlantApiTests {

    @Autowired
    MockMvc mockMvc;

    @Test
    void listsSeededPlants() throws Exception {
        mockMvc.perform(get("/api/masterdata/plants"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].plantCode").value("PLT001"))
                .andExpect(jsonPath("$[1].plantCode").value("PLT002"));
    }

    @Test
    void searchesPlantsByCodeOrName() throws Exception {
        mockMvc.perform(get("/api/masterdata/plants").param("q", "osaka"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].plantCode").value("PLT002"));

        mockMvc.perform(get("/api/masterdata/plants").param("q", "PLT001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Kobe Main Plant"));
    }

    @Test
    void getsPlantByCodeAndReturns404WhenMissing() throws Exception {
        mockMvc.perform(get("/api/masterdata/plants/PLT001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plantCode").value("PLT001"));

        mockMvc.perform(get("/api/masterdata/plants/NOPE"))
                .andExpect(status().isNotFound());
    }

    @Test
    void createsAndUpdatesPlant() throws Exception {
        mockMvc.perform(post("/api/masterdata/plants")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "plantCode": "PLT099",
                                  "name": "Nagoya Assembly Hub",
                                  "address": "7-8-9 Meieki, Nakamura-ku, Nagoya, Aichi",
                                  "active": true
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.plantCode").value("PLT099"))
                .andExpect(jsonPath("$.active").value(true));

        mockMvc.perform(put("/api/masterdata/plants/PLT099")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Nagoya Assembly Hub Updated",
                                  "address": "7-8-10 Meieki, Nakamura-ku, Nagoya, Aichi",
                                  "active": false
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Nagoya Assembly Hub Updated"))
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void returns409OnDuplicatePlantCode() throws Exception {
        mockMvc.perform(post("/api/masterdata/plants")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "plantCode": "PLT001",
                                  "name": "Duplicate Kobe",
                                  "address": "1-1-1 Kobe",
                                  "active": true
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLT001"));
    }

    @Test
    void returns400WithFieldErrorsOnInvalidPlant() throws Exception {
        mockMvc.perform(post("/api/masterdata/plants")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "plantCode": "",
                                  "name": "",
                                  "address": ""
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.plantCode").exists())
                .andExpect(jsonPath("$.fieldErrors.name").exists())
                .andExpect(jsonPath("$.fieldErrors.address").exists());
    }
}
