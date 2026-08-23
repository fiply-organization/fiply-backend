package com.typer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "football.sync.enabled=false")
@Import(TestcontainersConfiguration.class)
class OpenApiContractTest {

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;
    JsonNode paths;

    @BeforeEach
    void readTheDocument() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        String document = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        paths = new ObjectMapper().readTree(document).get("paths");
    }

    private boolean demandsAToken(String path, String method) {
        JsonNode operation = paths.get(path).get(method);
        assertThat(operation).as("no %s %s in the document", method, path).isNotNull();
        return operation.has("security")
                ? !operation.get("security").isEmpty()
                : true;
    }

    @Test
    void theCatalogIsDocumentedAsPublicBecauseThatIsWhatItIs() {
        assertThat(demandsAToken("/api/sports", "get"))
                .as("a padlock here tells a client to send a token the server does not want")
                .isFalse();
        assertThat(demandsAToken("/api/competitions/{id}/standings", "get")).isFalse();
        assertThat(demandsAToken("/api/fixtures/{id}/lineups", "get")).isFalse();
        assertThat(demandsAToken("/api/auth/email/start", "post")).isFalse();
    }

    @Test
    void everythingTouchingAPlayerStillAsksForOne() {
        assertThat(demandsAToken("/api/me/account", "get")).isTrue();
        assertThat(demandsAToken("/api/me/rank", "get")).isTrue();
        assertThat(demandsAToken("/api/leaderboard", "get")).isTrue();
        assertThat(demandsAToken("/api/groups", "post")).isTrue();
    }
}
