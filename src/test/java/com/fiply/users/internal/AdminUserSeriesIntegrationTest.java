package com.fiply.users.internal;

import com.fiply.IntegrationTest;
import com.fiply.shared.StatsGrain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class AdminUserSeriesIntegrationTest {

    private static final UUID ANDROID = UUID.fromString("c0000000-0000-0000-0000-0000000005c1");
    private static final UUID UNKNOWN = UUID.fromString("c0000000-0000-0000-0000-0000000005c2");
    private static final LocalDate DAY = LocalDate.of(2020, 3, 10);

    @Autowired
    AdminUserService adminUserService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from users where id in (?, ?)", ANDROID, UNKNOWN);
    }

    @Test
    void signUpsCountOnTheirDayInTheDisplayZone_perClient() {
        long before = adminUserService.series(DAY, DAY, StatsGrain.DAY).accountsBefore();
        insert(ANDROID, "series-android", "ANDROID", OffsetDateTime.parse("2020-03-10T00:30:00+01:00"));
        insert(UNKNOWN, "series-unknown", null, OffsetDateTime.parse("2020-03-09T23:30:00+01:00"));

        AdminUserSeries series = adminUserService.series(DAY, DAY, StatsGrain.DAY);

        assertThat(series.days()).singleElement().satisfies(day -> {
            assertThat(day.signUps()).isEqualTo(1);
            assertThat(day.android()).isEqualTo(1);
            assertThat(day.other()).isZero();
        });
        assertThat(series.accountsBefore()).as("the account from the evening before").isEqualTo(before + 1);
        assertThat(series.lastSeen().never()).isPositive();
    }

    @Test
    void perHour_signUpsFallInTheirHour_andDeletedAccountsAreCountedApart() {
        AdminUserSeries empty = adminUserService.series(DAY, DAY, StatsGrain.HOUR);
        insert(ANDROID, "series-android", "ANDROID", OffsetDateTime.parse("2020-03-10T14:20:00+01:00"));
        insert(UNKNOWN, "series-unknown", null, OffsetDateTime.parse("2020-03-09T23:30:00+01:00"));
        jdbcTemplate.update("update users set status = 'DELETED' where id in (?, ?)", ANDROID, UNKNOWN);

        AdminUserSeries series = adminUserService.series(DAY, DAY, StatsGrain.HOUR);

        assertThat(series.grain()).isEqualTo(StatsGrain.HOUR);
        assertThat(series.days()).hasSize(24);
        assertThat(series.days().get(14).signUps()).isEqualTo(1);
        assertThat(series.days().get(14).deleted()).isEqualTo(1);
        assertThat(series.accountsBefore()).isEqualTo(empty.accountsBefore() + 1);
        assertThat(series.activeBefore()).as("the deleted account from the evening before").isEqualTo(empty.activeBefore());
    }

    private void insert(UUID id, String login, String client, OffsetDateTime createdAt) {
        jdbcTemplate.update("""
                insert into users (id, login, email, role, status, points, created_at, updated_at, signup_client)
                values (?, ?, ?, 'USER', 'ACTIVE', 0, ?, ?, ?)
                """, id, login, login + "@example.com", createdAt, createdAt, client);
    }
}
