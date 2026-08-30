package com.typer.football;

import com.typer.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class CatalogCacheHeadersTest {

    private static final String SHARED_CACHE = "max-age=60, public";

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
    void theEdgeMayCacheExactlyWhatTheOriginCaches() throws Exception {
        mockMvc.perform(get("/api/competitions/999999/standings"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, SHARED_CACHE));
        mockMvc.perform(get("/api/competitions/999999/leaders"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, SHARED_CACHE));
    }

    @Test
    @Sql("/db/distribution-seed.sql")
    void aScreenWaitingForItsDataIsCachedTheSameAsAFullOne() throws Exception {
        mockMvc.perform(get("/api/fixtures/950001/lineups"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, SHARED_CACHE));
        mockMvc.perform(get("/api/fixtures/950001/stats"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, SHARED_CACHE));
    }

    @Test
    void everythingElseKeepsTheNoStoreSpringSecurityPutsThere() throws Exception {
        mockMvc.perform(get("/api/sports"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")));
    }

    @Test
    void aMatchWeDoNotHaveIsNotWorthCachingForAMinute() throws Exception {
        mockMvc.perform(get("/api/fixtures/999999/lineups"))
                .andExpect(status().isNotFound())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, not(containsString("public"))));
    }
}
