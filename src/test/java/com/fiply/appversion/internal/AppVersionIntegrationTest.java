package com.fiply.appversion.internal;

import com.fiply.IntegrationTest;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class AppVersionIntegrationTest {

    private static final UUID ADMIN = UUID.fromString("a99e0000-0000-0000-0000-000000000001");
    private static final String INITIAL = """
            {"latestVersion": "1.0.0", "minSupportedVersion": null, "whatsNew": []}
            """;

    @Autowired
    WebApplicationContext context;

    @Autowired
    JdbcTemplate jdbcTemplate;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("update app_versions set latest_version = '1.0.0', min_supported_version = null, "
                + "whats_new = '{}'");
        jdbcTemplate.update("delete from admin_actions where admin_id = ?", ADMIN);
    }

    @Test
    void bothPlatformsStartAtTheReleasedVersionAndBlockNobody() throws Exception {
        assertPublic("IOS", INITIAL);
        assertPublic("ANDROID", INITIAL);
    }

    @Test
    void aPlatformWeDoNotShipIsRefused() throws Exception {
        mockMvc.perform(get("/api/app-version").param("platform", "WEB")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/app-version")).andExpect(status().isBadRequest());
    }

    @Test
    void anAdminChangesOnePlatformAndTheOtherStaysAsItWas() throws Exception {
        String change = """
                {"latestVersion": "1.0.10", "minSupportedVersion": "1.0.9", "whatsNew": ["Szybszy start", "Nowe rangi"]}
                """;
        set("IOS", change).andExpect(status().isOk()).andExpect(jsonPath("$.platform").value("IOS"));

        assertPublic("IOS", change);
        assertPublic("ANDROID", INITIAL);
        mockMvc.perform(get("/api/admin/app-versions")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].platform").value("IOS"))
                .andExpect(jsonPath("$[0].latestVersion").value("1.0.10"))
                .andExpect(jsonPath("$[1].platform").value("ANDROID"));
        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(jdbcTemplate.queryForList(
                "select target_id from admin_actions where admin_id = ? and action = 'SET_APP_VERSION'",
                String.class, ADMIN)).containsExactly("app-version-IOS"));
    }

    @Test
    void theOldestSupportedVersionMayEqualTheNewestOne() throws Exception {
        set("ANDROID", """
                {"latestVersion": "1.0.1", "minSupportedVersion": "1.0.1", "whatsNew": []}
                """).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"latestVersion\": \"1.0.9\", \"minSupportedVersion\": \"1.0.10\", \"whatsNew\": []}",
            "{\"latestVersion\": \"1.0.1\", \"minSupportedVersion\": \"10.0.1\", \"whatsNew\": []}",
            "{\"latestVersion\": \"1.0\", \"whatsNew\": []}",
            "{\"latestVersion\": \"v1.0.1\", \"whatsNew\": []}",
            "{\"whatsNew\": []}",
            "{\"latestVersion\": \"1.0.1\"}",
            "{\"latestVersion\": \"1.0.1\", \"whatsNew\": [\" \"]}",
            "{\"latestVersion\": \"1.0.1\", \"whatsNew\": [\"a\", \"b\", \"c\", \"d\"]}"
    })
    void aTypoIsRefusedAndNothingChanges(String body) throws Exception {
        set("IOS", body).andExpect(status().isBadRequest());

        assertPublic("IOS", INITIAL);
    }

    private ResultActions set(String platform, String body) throws Exception {
        return mockMvc.perform(put("/api/admin/app-versions/" + platform)
                .with(jwt().jwt(token -> token.subject(ADMIN.toString()))
                        .authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private void assertPublic(String platform, String expected) throws Exception {
        mockMvc.perform(get("/api/app-version").param("platform", platform))
                .andExpect(status().isOk())
                .andExpect(content().json(expected, JsonCompareMode.STRICT));
    }
}
