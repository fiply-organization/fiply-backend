package com.typer.users.internal;

import com.typer.TestcontainersConfiguration;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.jdbc.Sql;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "football.sync.enabled=false")
@Import(TestcontainersConfiguration.class)
@Sql("/db/account-deletion-seed.sql")
class AccountDeletionIntegrationTest {

    private static final UUID LEAVING = UUID.fromString("99e00000-0000-0000-0000-000000000001");
    private static final UUID STAYING = UUID.fromString("99e00000-0000-0000-0000-000000000002");
    private static final UUID OWNED_GROUP = UUID.fromString("99a00000-0000-0000-0000-000000000001");
    private static final UUID JOINED_GROUP = UUID.fromString("99a00000-0000-0000-0000-000000000002");

    @Autowired
    AccountUpdateService accountUpdateService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void signInAsTheLeavingPlayer() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(LEAVING.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @AfterEach
    void signOutOnceTheCleanupHasSettled() {
        Awaitility.await().atMost(Duration.ofSeconds(10)).until(
                () -> count("select count(*) from group_members where user_id = ?", LEAVING) == 0);
        SecurityContextHolder.clearContext();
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
    }

    @Test
    void theGroupTheyRanIsDissolvedAndTheOneTheyJoinedSurvives() {
        accountUpdateService.deleteAccount();

        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(count("select count(*) from groups where id = ?", OWNED_GROUP))
                    .as("a group cannot stay behind with nobody able to run it")
                    .isZero();
            assertThat(count("select count(*) from group_members where group_id = ?", OWNED_GROUP)).isZero();
            assertThat(count("select count(*) from group_leagues where group_id = ?", OWNED_GROUP)).isZero();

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
