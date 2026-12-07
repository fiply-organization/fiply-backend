package com.fiply.users.internal;

import com.fiply.IntegrationTest;
import com.fiply.users.internal.domain.UserRepository;
import com.fiply.users.internal.identity.AuthTokens;
import com.fiply.users.internal.identity.SuspendedAccounts;
import com.fiply.users.internal.identity.token.TokenService;
import com.fiply.shared.LedGroups;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@Sql("/db/account-deletion-seed.sql")
class AccountDeletionIntegrationTest {

    private static final UUID LEAVING = UUID.fromString("99e00000-0000-0000-0000-000000000001");
    private static final UUID STAYING = UUID.fromString("99e00000-0000-0000-0000-000000000002");
    private static final UUID LEADER = UUID.fromString("99e00000-0000-0000-0000-000000000003");
    private static final UUID GROUP_RUN_ALONE = UUID.fromString("99a00000-0000-0000-0000-000000000001");
    private static final UUID JOINED_GROUP = UUID.fromString("99a00000-0000-0000-0000-000000000002");
    private static final UUID LEADERS_GROUP = UUID.fromString("99a00000-0000-0000-0000-000000000003");

    @Autowired
    AccountUpdateService accountUpdateService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    SuspendedAccounts suspendedAccounts;

    @Autowired
    TokenService tokenService;

    @Autowired
    UserRepository userRepository;

    @Autowired
    WebApplicationContext context;

    @BeforeEach
    void signInAsTheLeavingPlayer() {
        signedInAs(LEAVING);
    }

    private void signedInAs(UUID userId) {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(userId.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @AfterEach
    void signOutOnceTheCleanupHasSettled() {
        for (UUID player : List.of(LEAVING, LEADER)) {
            if ("DELETED".equals(jdbcTemplate.queryForObject("select status from users where id = ?", String.class, player))) {
                Awaitility.await().atMost(Duration.ofSeconds(10)).until(
                        () -> count("select count(*) from group_members where user_id = ?", player) == 0);
            }
        }
        SecurityContextHolder.clearContext();
        suspendedAccounts.clear(LEAVING);
    }

    private int count(String sql, Object... args) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    @Test
    void deletingAnAccountAnonymisesItAndCutsEverySession() {
        accountUpdateService.deleteAccount();

        assertThat(jdbcTemplate.queryForObject(
                "select status from users where id = ?", String.class, LEAVING)).isEqualTo("DELETED");
        assertThat(jdbcTemplate.queryForObject(
                "select email from users where id = ?", String.class, LEAVING))
                .as("no personal data left on the row")
                .doesNotContain("leaving@example.com");
        assertThat(jdbcTemplate.queryForObject(
                "select points from users where id = ?", Integer.class, LEAVING))
                .as("points stay, otherwise other players' rankings would shift")
                .isEqualTo(12);
        assertThat(count("select count(*) from user_identities where user_id = ?", LEAVING))
                .as("no provider can sign back into a deleted account")
                .isZero();
        assertThat(count("select count(*) from refresh_tokens where user_id = ? and revoked_at is null", LEAVING))
                .isZero();
        assertThat(suspendedAccounts.blockOf(LEAVING.toString()))
                .as("the access token still has minutes to live, and with it the account would grow back the "
                        + "devices and settings the deletion just erased")
                .isEqualTo(SuspendedAccounts.Block.DELETED);
    }

    @Test
    void aSecondDeviceRefreshingAfterTheDeletionIsToldTheAccountIsGone() throws Exception {
        AuthTokens otherPhone = tokenService.issueFor(userRepository.findById(LEAVING).orElseThrow());
        String spent = tokenService.issueFor(userRepository.findById(LEAVING).orElseThrow()).refreshToken();
        tokenService.refresh(spent);
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();

        accountUpdateService.deleteAccount();

        refresh(mockMvc, otherPhone.refreshToken())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.reason").value("ACCOUNT_DELETED"));
        refresh(mockMvc, spent)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.reason").value("ACCOUNT_DELETED"));
        refresh(mockMvc, "not-a-token-anybody-was-given")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.reason").doesNotExist());
        assertThat(count("select count(*) from refresh_tokens where user_id = ? and revoked_at is null", LEAVING))
                .as("the refusal hands out nothing new")
                .isZero();
    }

    private static ResultActions refresh(MockMvc mockMvc, String refreshToken) throws Exception {
        return mockMvc.perform(post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refreshToken + "\"}"));
    }

    @Test
    void aPlayerRunningAGroupWithOthersIsToldToHandItOverFirst() {
        signedInAs(LEADER);

        assertThatThrownBy(() -> accountUpdateService.deleteAccount())
                .isInstanceOfSatisfying(AccountDeletionRefusedException.class, e ->
                        assertThat(e.groups()).containsExactly(
                                new LedGroups.LedGroup(LEADERS_GROUP, "Group the leader runs")));
        assertThat(jdbcTemplate.queryForObject("select status from users where id = ?", String.class, LEADER))
                .isEqualTo("ACTIVE");
    }

    @Test
    void theGroupTheyRanAloneGoesWithThemAndTheOneTheyJoinedSurvives() {
        accountUpdateService.deleteAccount();

        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(count("select count(*) from groups where id = ?", GROUP_RUN_ALONE))
                    .as("nobody is left to play in it")
                    .isZero();
            assertThat(count("select count(*) from group_members where group_id = ?", GROUP_RUN_ALONE)).isZero();
            assertThat(count("select count(*) from group_leagues where group_id = ?", GROUP_RUN_ALONE)).isZero();

            assertThat(count("select count(*) from groups where id = ?", JOINED_GROUP))
                    .as("somebody else's group is none of our business")
                    .isEqualTo(1);
            assertThat(count("select count(*) from group_members where group_id = ? and user_id = ?",
                    JOINED_GROUP, LEAVING)).isZero();
            assertThat(count("select count(*) from group_members where group_id = ? and user_id = ?",
                    JOINED_GROUP, STAYING)).isEqualTo(1);
        });
    }

    @Test
    void theirDevicesStopReceivingPush() {
        accountUpdateService.deleteAccount();

        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(count("select count(*) from device_tokens where user_id = ?", LEAVING)).isZero();
            assertThat(count("select count(*) from notification_settings where user_id = ?", LEAVING)).isZero();
        });
    }
}
