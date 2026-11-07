package com.fiply.users.internal;

import com.fiply.IntegrationTest;
import com.fiply.users.internal.domain.ClientKind;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class PlayerSightingsIntegrationTest {

    private static final UUID NEWCOMER = UUID.fromString("5ee00000-0000-0000-0000-000000000001");
    private static final UUID VETERAN = UUID.fromString("5ee00000-0000-0000-0000-000000000002");

    @Autowired
    PlayerSightings sightings;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    StringRedisTemplate redis;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from users where id::text like '5ee00000-%'");
        redis.delete(List.of("users:seen:" + NEWCOMER, "users:seen:" + VETERAN));
    }

    private void account(UUID id, String login, String age) {
        jdbcTemplate.update("""
                insert into users (id, login, email, role, status, points, created_at, updated_at)
                values (?, ?, ?, 'USER', 'ACTIVE', 0, now() - cast(? as interval), now())
                """, id, login, login + "@example.com", age);
    }

    private Map<String, Object> row(UUID id) {
        return jdbcTemplate.queryForMap(
                "select signup_client, last_seen_at, last_seen_client from users where id = ?", id);
    }

    @Test
    void aNewAccountKeepsWhereItSignedUpFromAndEveryAccountWhenItWasLastSeen() {
        account(NEWCOMER, "seen_new", "1 hour");
        account(VETERAN, "seen_old", "40 days");

        sightings.seen(NEWCOMER, ClientKind.ANDROID);
        sightings.seen(VETERAN, ClientKind.IOS);

        assertThat(row(NEWCOMER).get("signup_client")).isEqualTo("ANDROID");
        assertThat(row(NEWCOMER).get("last_seen_at")).isNotNull();
        assertThat(row(VETERAN).get("signup_client"))
                .as("an account that predates the field is not told it signed up from today's phone")
                .isNull();
        assertThat(row(VETERAN).get("last_seen_client")).isEqualTo("IOS");
    }

    @Test
    void aSecondRequestWithinTenMinutesWritesNothing() {
        account(NEWCOMER, "seen_twice", "1 hour");
        sightings.seen(NEWCOMER, ClientKind.ANDROID);

        sightings.seen(NEWCOMER, ClientKind.WEB);

        assertThat(row(NEWCOMER).get("last_seen_client")).isEqualTo("ANDROID");
        assertThat(row(NEWCOMER).get("signup_client")).isEqualTo("ANDROID");
    }
}
