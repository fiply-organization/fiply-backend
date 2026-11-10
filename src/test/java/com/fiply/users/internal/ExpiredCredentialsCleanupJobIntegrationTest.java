package com.fiply.users.internal;

import com.fiply.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@Sql("/db/account-deletion-seed.sql")
class ExpiredCredentialsCleanupJobIntegrationTest {

    private static final UUID PLAYER = UUID.fromString("99e00000-0000-0000-0000-000000000002");
    private static final UUID LONG_EXPIRED_TOKEN = UUID.randomUUID();
    private static final UUID JUST_EXPIRED_TOKEN = UUID.randomUUID();
    private static final UUID LIVE_TOKEN = UUID.randomUUID();
    private static final UUID LONG_EXPIRED_CODE = UUID.randomUUID();
    private static final UUID JUST_EXPIRED_CODE = UUID.randomUUID();
    private static final UUID LIVE_CODE = UUID.randomUUID();

    @Autowired
    ExpiredCredentialsCleanupJob job;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void removeTheRowsOfThisTest() {
        jdbcTemplate.update("delete from refresh_tokens where id in (?, ?, ?)",
                LONG_EXPIRED_TOKEN, JUST_EXPIRED_TOKEN, LIVE_TOKEN);
        jdbcTemplate.update("delete from email_login_codes where id in (?, ?, ?)",
                LONG_EXPIRED_CODE, JUST_EXPIRED_CODE, LIVE_CODE);
    }

    @Test
    void removesOnlyCredentialsExpiredLongerThanTheGrace() {
        token(LONG_EXPIRED_TOKEN, "now() - interval '3 days'");
        token(JUST_EXPIRED_TOKEN, "now() - interval '1 hour'");
        token(LIVE_TOKEN, "now() + interval '30 days'");
        code(LONG_EXPIRED_CODE, "now() - interval '3 days'");
        code(JUST_EXPIRED_CODE, "now() - interval '1 hour'");
        code(LIVE_CODE, "now() + interval '10 minutes'");

        job.removeExpired();

        assertThat(ids("select id from refresh_tokens where id in (?, ?, ?)",
                LONG_EXPIRED_TOKEN, JUST_EXPIRED_TOKEN, LIVE_TOKEN))
                .containsExactlyInAnyOrder(JUST_EXPIRED_TOKEN, LIVE_TOKEN);
        assertThat(ids("select id from email_login_codes where id in (?, ?, ?)",
                LONG_EXPIRED_CODE, JUST_EXPIRED_CODE, LIVE_CODE))
                .containsExactlyInAnyOrder(JUST_EXPIRED_CODE, LIVE_CODE);
    }

    private void token(UUID id, String expiresAt) {
        jdbcTemplate.update("insert into refresh_tokens (id, user_id, token_hash, issued_at, expires_at) "
                + "values (?, ?, ?, now() - interval '31 days', " + expiresAt + ")", id, PLAYER, id.toString());
    }

    private void code(UUID id, String expiresAt) {
        jdbcTemplate.update("insert into email_login_codes (id, email, purpose, code_hash, created_at, expires_at) "
                + "values (?, ?, 'LOGIN', ?, now() - interval '4 days', " + expiresAt + ")",
                id, id + "@cleanup.example.com", id.toString());
    }

    private List<UUID> ids(String sql, Object... args) {
        return jdbcTemplate.queryForList(sql, UUID.class, args);
    }
}
