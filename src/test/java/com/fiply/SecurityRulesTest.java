package com.fiply;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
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
        mockMvc.perform(get("/api/scoring-rules")).andExpect(status().isOk());
        mockMvc.perform(get("/api/app-version").param("platform", "IOS")).andExpect(status().isOk());
        mockMvc.perform(get("/api/account-export/not-a-token-we-issued")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/sports")).andExpect(status().isOk());
        mockMvc.perform(get("/api/sports/football/competitions")).andExpect(status().isOk());
        mockMvc.perform(get("/api/sports/catalogue")).andExpect(status().isOk());
        mockMvc.perform(get("/api/fixtures/999999")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/fixtures/999999/players")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/fixtures/999999/candidates")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/fixtures/999999/events")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/fixtures/999999/lineups")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/fixtures/999999/stats")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/fixtures/999999/form")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/competitions/999999/standings")).andExpect(status().isOk());
        mockMvc.perform(get("/api/competitions/999999/bracket")).andExpect(status().isOk());
        mockMvc.perform(get("/api/competitions/999999/leaders")).andExpect(status().isOk());
        mockMvc.perform(get("/api/competitions/999999/players").param("search", "lew")).andExpect(status().isOk());
        mockMvc.perform(get("/api/competitions/999999/teams")).andExpect(status().isOk());
    }

    @Test
    void petitionsAreSignedAndCountedFromThePublicWebsiteWithoutAToken() throws Exception {
        mockMvc.perform(get("/api/petitions/lewandowski-2020")).andExpect(status().isOk());
        mockMvc.perform(get("/api/petitions/no-such-petition")).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/petition-signatures")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/petition-signatures/confirm")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"not-a-token-we-sent\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/petition-signatures/withdraw")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"not-a-token-we-sent\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void livenessAndReadinessAnswerTheOrchestratorWithoutAToken() throws Exception {
        answersAnonymously("/actuator/health");
        answersAnonymously("/actuator/health/readiness");
        answersAnonymously("/actuator/health/liveness");
    }

    @Test
    void thePublicHealthCheckAnswersAnUptimeMonitorWithoutATokenAndWithoutDetails() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"status\":\"UP\"}", JsonCompareMode.STRICT));
        mockMvc.perform(head("/api/health")).andExpect(status().isOk());
    }

    @Test
    void prometheusScrapesMetricsWithoutAToken() throws Exception {
        int status = mockMvc.perform(get("/actuator/prometheus")).andReturn().getResponse().getStatus();
        assertThat(status)
                .as("Prometheus scrapes inside the Docker network without a token; the proxy never forwards /actuator")
                .isNotIn(401, 403);
    }

    private void answersAnonymously(String path) throws Exception {
        int status = mockMvc.perform(get(path)).andReturn().getResponse().getStatus();
        assertThat(status)
                .as("%s has to reach the orchestrator without a token; whether it answers UP or "
                        + "OUT_OF_SERVICE is a different question and depends on what is reachable", path)
                .isNotIn(401, 403);
    }

    @Test
    void theRefusalWithoutATokenIsAProblemDetailInUtf8() throws Exception {
        mockMvc.perform(get("/api/me/groups"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Content-Type", "application/problem+json;charset=UTF-8"))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void userEndpoints_return401WithoutToken() throws Exception {
        mockMvc.perform(get("/api/me/groups")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/groups/limits")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/fixtures/555/my-prediction")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/fixtures/555/prediction/result")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/competitions/555/fixtures").param("date", "2026-07-06")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/competitions/counts").param("date", "2026-07-06")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/fixtures/555/predictions/distribution")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/fixtures/555/live")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/leaderboard").param("groupId", "00000000-0000-0000-0000-000000000001"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/leaderboard/ladder")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/compare/00000000-0000-0000-0000-000000000001"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/compare/00000000-0000-0000-0000-000000000001/fixtures")
                        .param("leagueApiId", "39").param("season", "2025"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/social"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/competitions/555/season-markets")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/season-markets")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/fixtures/days").param("month", "2026-08")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/me/devices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"abc\",\"platform\":\"ANDROID\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/notification-settings")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/account")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/stats")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/stats/competitions")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/predictions")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/00000000-0000-0000-0000-000000000001"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/00000000-0000-0000-0000-000000000001/stats"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/00000000-0000-0000-0000-000000000001/stats/competitions"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/rank")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/rank/history")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/rank/form")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/rank/seasons")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/rank/events")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/me/rank/events/seen")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"upTo\":1}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/00000000-0000-0000-0000-000000000001/fixtures")
                        .param("date", "2026-08-01").param("groupId", "00000000-0000-0000-0000-000000000002"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/00000000-0000-0000-0000-000000000001/fixtures/days")
                        .param("month", "2026-08").param("groupId", "00000000-0000-0000-0000-000000000002"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/00000000-0000-0000-0000-000000000001/season-markets")
                        .param("groupId", "00000000-0000-0000-0000-000000000002"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/competitions/555/users/00000000-0000-0000-0000-000000000001/season-markets")
                        .param("groupId", "00000000-0000-0000-0000-000000000002"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/00000000-0000-0000-0000-000000000001/rank"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/00000000-0000-0000-0000-000000000001/rank/history"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/00000000-0000-0000-0000-000000000001/rank/form"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/00000000-0000-0000-0000-000000000001/rank/seasons"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/me/account")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirm\":true}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/me/account/export")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/me/account/identities")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"APPLE\",\"idToken\":\"token\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/me/account/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"joki\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/me/account/email/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"new@example.com\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/me/account/email/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"new@example.com\",\"code\":\"123456\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/me/account/email/current/start"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/me/account/email/current/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"123456\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/groups/00000000-0000-0000-0000-000000000001")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/groups/00000000-0000-0000-0000-000000000001/members/"
                        + "00000000-0000-0000-0000-000000000002"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/achievements")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/me/achievements/seen")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"key\":\"SCORERS\",\"level\":1}]}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/00000000-0000-0000-0000-000000000001/achievements"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/00000000-0000-0000-0000-000000000001/badges"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/badges")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/me/badges/seen")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keys\":[\"2027-01\"]}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/friends")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/users/00000000-0000-0000-0000-000000000002/report")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"SPAM\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/reports")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/sync/squads")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/sync/quota")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/sync/jobs")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/sync/jobs/kit-backfill/runs")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/fixtures/555/settlement")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/fixtures/unsettled")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/health")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/season-markets/unlock")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/admin/season-markets/unlock")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/app-versions")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/admin/app-versions/IOS")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/admin/groups/00000000-0000-0000-0000-0000000000a1/limits")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/admin/groups/00000000-0000-0000-0000-0000000000a1/owner")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/groups/00000000-0000-0000-0000-0000000000a1/invite-code")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/admin/users/00000000-0000-0000-0000-0000000000a1/login")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/admin/users/00000000-0000-0000-0000-0000000000a1/email")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/users/00000000-0000-0000-0000-0000000000a1/sign-out")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/audit")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/users/00000000-0000-0000-0000-0000000000a1/predictions")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/users/00000000-0000-0000-0000-0000000000a1/season-markets")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/users/00000000-0000-0000-0000-0000000000a1/season-markets/39")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/users/00000000-0000-0000-0000-0000000000a1/friends")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/users/00000000-0000-0000-0000-0000000000a1/blocks")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/users/00000000-0000-0000-0000-0000000000a1/warnings")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/users/00000000-0000-0000-0000-0000000000a1/warnings")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/users/00000000-0000-0000-0000-0000000000a1/test-pushes/ranks")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/users/00000000-0000-0000-0000-0000000000a1/test-pushes/badges")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/petitions")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/petitions/lewandowski-2020/signatures")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/petitions/lewandowski-2020/signatures.csv")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/announcements")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/groups/00000000-0000-0000-0000-0000000000a1/announcement")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/fixtures/555/result")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/admin/fixtures/555/result")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/admin/fixtures/555/result")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/warnings")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/me/warnings/00000000-0000-0000-0000-0000000000a1/acknowledgement")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/competitions/2/seasons/2025/bracket-path"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/admin/competitions/2/seasons/2025/bracket-path"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/admin/competitions/2/seasons/2025/bracket-path"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/friends/invitations")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/friends/link")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/me/friends/00000000-0000-0000-0000-000000000002"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/me/friends/00000000-0000-0000-0000-000000000002"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/me/friends/00000000-0000-0000-0000-000000000002/invitation"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/friends/by-link/7X3K9QMF")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/blocks")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/me/blocks/00000000-0000-0000-0000-000000000002"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/me/blocks/00000000-0000-0000-0000-000000000002"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/me/friends/by-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"karol\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/me/friends/by-link")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"7X3K9QMF\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/groups/by-code/7X3K9QMF")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/groups/00000000-0000-0000-0000-000000000001/invitations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"00000000-0000-0000-0000-000000000002\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/groups/00000000-0000-0000-0000-000000000001/invitations/"
                        + "00000000-0000-0000-0000-000000000002"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/00000000-0000-0000-0000-000000000002/group-invite-options"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/groups/invitations")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/me/groups/invitations/00000000-0000-0000-0000-000000000001"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/me/groups/invitations/00000000-0000-0000-0000-000000000001"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/groups")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ekipa\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/competitions/555/season-predictions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"picks\":[{\"type\":\"TOP_SCORER\",\"playerApiId\":7001}]}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/fixtures/555/prediction")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"homeGoals\":2,\"awayGoals\":1}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminEndpoints_turnAwayAPlayerWithoutTheAdminRole() throws Exception {
        mockMvc.perform(get("/api/admin/reports")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/reports")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/admin/sync/squads")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/fixtures/555/settlement")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/sync/squads")
                        .with(jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isAccepted());
        mockMvc.perform(get("/api/admin/sync/quota")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/sync/quota")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/sync/jobs")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/sync/jobs")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/admin/sync/jobs/kit-backfill/runs")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/sync/jobs/no-such-job/runs")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/admin/competitions/2/seasons/2025/bracket-path")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/season-markets/unlock")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/admin/season-markets/unlock")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/app-versions")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/admin/app-versions/IOS")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/admin/groups/00000000-0000-0000-0000-0000000000a1/limits")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/admin/groups/00000000-0000-0000-0000-0000000000a1/owner")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/groups/00000000-0000-0000-0000-0000000000a1/invite-code")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/admin/users/00000000-0000-0000-0000-0000000000a1/login")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/admin/users/00000000-0000-0000-0000-0000000000a1/email")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/users/00000000-0000-0000-0000-0000000000a1/sign-out")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/audit")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/users/00000000-0000-0000-0000-0000000000a1/predictions")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/users/00000000-0000-0000-0000-0000000000a1/season-markets")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/users/00000000-0000-0000-0000-0000000000a1/season-markets/39")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/users/00000000-0000-0000-0000-0000000000a1/friends")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/users/00000000-0000-0000-0000-0000000000a1/blocks")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/users/00000000-0000-0000-0000-0000000000a1/warnings")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/users/00000000-0000-0000-0000-0000000000a1/warnings")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/petitions")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/petitions/lewandowski-2020/signatures")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/petitions/lewandowski-2020/signatures.csv")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/announcements")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/users/00000000-0000-0000-0000-0000000000a1/test-pushes/ranks")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/users/00000000-0000-0000-0000-0000000000a1/test-pushes/badges")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/groups/00000000-0000-0000-0000-0000000000a1/announcement")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/fixtures/555/result")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/admin/fixtures/555/result")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/admin/fixtures/555/result")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/admin/competitions/2/seasons/2025/bracket-path")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/competitions/999999/seasons/1900/bracket-path")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/admin/fixtures/unsettled")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/fixtures/unsettled")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/health")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/health")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events.waiting").isNumber())
                .andExpect(jsonPath("$.mail.sent").isNumber());
    }

    @Test
    void adminPanelEndpoints_areForAdminsOnly() throws Exception {
        List<String> reads = List.of("/api/admin/users", "/api/admin/stats/users", "/api/admin/groups",
                "/api/admin/stats/groups", "/api/admin/stats/predictions", "/api/admin/stats/push",
                "/api/admin/stats/users/returns", "/api/admin/stats/invitations/series",
                "/api/admin/stats/activation?from=2026-11-01&to=2026-11-30",
                "/api/admin/users?sort=LAST_SEEN&direction=ASC&status=ACTIVE&client=IOS&named=true&role=USER",
                "/api/admin/groups?sort=MEMBERS&direction=ASC&minMembers=1&maxMembers=5&playing=true&leagueApiId=39",
                "/api/admin/jobs", "/api/admin/stats/users/series", "/api/admin/stats/groups/series",
                "/api/admin/stats/predictions/series?from=2026-11-01&to=2026-11-30",
                "/api/admin/users/" + UUID.randomUUID() + "/bets",
                "/api/admin/audit?action=SUSPEND&since=2026-12-01T00:00:00Z&until=2027-01-01T00:00:00Z");
        for (String path : reads) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(path).with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get(path).with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                    .andExpect(status().isOk());
        }
        String unknown = "/" + UUID.randomUUID();
        mockMvc.perform(get("/api/admin/users" + unknown)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/users" + unknown)
                        .with(jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/admin/groups" + unknown)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/groups" + unknown)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminPanelActions_areForAdminsOnly() throws Exception {
        String id = UUID.randomUUID().toString();
        String other = UUID.randomUUID().toString();
        List<Supplier<MockHttpServletRequestBuilder>> actions = List.of(
                () -> put("/api/admin/reports/" + id + "/resolution").contentType(MediaType.APPLICATION_JSON).content("{}"),
                () -> delete("/api/admin/reports/" + id + "/resolution"),
                () -> put("/api/admin/users/" + id + "/suspension").contentType(MediaType.APPLICATION_JSON).content("{}"),
                () -> delete("/api/admin/users/" + id + "/suspension"),
                () -> delete("/api/admin/users/" + id),
                () -> put("/api/admin/groups/" + id).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"X\"}"),
                () -> delete("/api/admin/groups/" + id),
                () -> put("/api/admin/groups/" + id + "/members/" + other),
                () -> delete("/api/admin/groups/" + id + "/members/" + other),
                () -> post("/api/admin/role-changes/code"),
                () -> put("/api/admin/users/" + id + "/role").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ADMIN\",\"code\":\"123456\"}"));
        for (Supplier<MockHttpServletRequestBuilder> action : actions) {
            mockMvc.perform(action.get()).andExpect(status().isUnauthorized());
            mockMvc.perform(action.get().with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                    .andExpect(status().isForbidden());
            mockMvc.perform(action.get().with(jwt().jwt(token -> token.subject(other))
                            .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                    .andExpect(status().isNotFound());
        }
    }

    @Test
    void corsPreflight_fromAllowedOrigin_isAllowed() throws Exception {
        mockMvc.perform(options("/api/auth/social")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
    }
}
