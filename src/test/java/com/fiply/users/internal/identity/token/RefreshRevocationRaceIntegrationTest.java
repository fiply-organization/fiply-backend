package com.fiply.users.internal.identity.token;

import com.fiply.IntegrationTest;
import com.fiply.users.internal.AdminAccountService;
import com.fiply.users.internal.identity.SuspendedAccounts;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class RefreshRevocationRaceIntegrationTest {

    private static final UUID PLAYER = UUID.fromString("93e00000-0000-0000-0000-0000000000c1");
    private static final UUID ADMIN = UUID.fromString("93e00000-0000-0000-0000-0000000000c2");

    @Autowired
    RefreshTokenService refreshTokenService;

    @Autowired
    AdminAccountService adminAccountService;

    @Autowired
    SuspendedAccounts suspendedAccounts;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void givenAPlayer() {
        jdbcTemplate.update("""
                insert into users (id, login, email, role, status, points, created_at, updated_at)
                values (?, 'racer', 'racer@example.com', 'USER', 'ACTIVE', 0, now(), now())
                on conflict (id) do nothing
                """, PLAYER);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from refresh_tokens where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from users where id = ?", PLAYER);
        suspendedAccounts.clear(PLAYER);
    }

    private int activeTokens() {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from refresh_tokens where user_id = ? and revoked_at is null",
                Integer.class, PLAYER);
        return count == null ? 0 : count;
    }

    private int sessionsWaitingOnALock() {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from pg_stat_activity where datname = current_database() and wait_event_type = 'Lock'",
                Integer.class);
        return count == null ? 0 : count;
    }

    @Test
    void aRotationInFlightDoesNotLeaveASessionBehindTheSuspension() throws Exception {
        String raw = refreshTokenService.issue(PLAYER).raw();

        CompletableFuture<Void> suspension;
        try {
            suspension = transactionTemplate.execute(status -> {
                refreshTokenService.rotate(raw);
                CompletableFuture<Void> started = CompletableFuture.runAsync(this::suspendAsAdmin);
                Awaitility.await().atMost(Duration.ofSeconds(10)).until(() -> sessionsWaitingOnALock() > 0);
                return started;
            });
        } finally {
            SecurityContextHolder.clearContext();
        }
        suspension.get(10, TimeUnit.SECONDS);

        assertThat(activeTokens())
                .as("the successor the rotation committed while the suspension waited must be revoked too, "
                        + "or it rotates on as if nothing happened")
                .isZero();
    }

    private void suspendAsAdmin() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(ADMIN.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        try {
            adminAccountService.suspend(PLAYER, "race", null);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
