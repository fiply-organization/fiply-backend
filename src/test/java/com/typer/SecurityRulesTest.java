package com.typer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "football.sync.enabled=false")
@Import(TestcontainersConfiguration.class)
class SecurityRulesTest {

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    void publicCatalogEndpoints_areReachableWithoutToken() throws Exception {
        mockMvc.perform(get("/api/sports")).andExpect(status().isOk());
        mockMvc.perform(get("/api/sports/football/competitions")).andExpect(status().isOk());
        mockMvc.perform(get("/api/competitions/counts").param("date", "2026-07-06")).andExpect(status().isOk());
        mockMvc.perform(get("/api/fixtures/999999")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/fixtures/999999/players")).andExpect(status().isNotFound());
    }

    @Test
    void userEndpoints_return401WithoutToken() throws Exception {
        mockMvc.perform(get("/api/me/groups")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/fixtures/555/my-prediction")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/fixtures/555/prediction/result")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/competitions/555/fixtures").param("date", "2026-07-06")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/fixtures/555/prediction")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"homeGoals\":2,\"awayGoals\":1}"))
                .andExpect(status().isUnauthorized());
    }
}
