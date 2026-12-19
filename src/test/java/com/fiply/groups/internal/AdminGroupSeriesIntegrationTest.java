package com.fiply.groups.internal;

import com.fiply.IntegrationTest;
import com.fiply.shared.StatsGrain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class AdminGroupSeriesIntegrationTest {

    private static final UUID GROUP = UUID.fromString("c0000000-0000-0000-0000-0000000005d1");
    private static final LocalDate DAY = LocalDate.of(2020, 3, 10);
    private static final OffsetDateTime CREATED = OffsetDateTime.parse("2020-03-10T10:00:00+01:00");

    @Autowired
    AdminGroupSeriesService seriesService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from group_members where group_id = ?", GROUP);
        jdbcTemplate.update("delete from groups where id = ?", GROUP);
    }

    @Test
    void aNewGroupAndItsJoinsCountOnTheirDays_theOwnerNotCountedAsAJoin() {
        jdbcTemplate.update("insert into groups (id, name, invite_code, created_at) values (?, 'Series', 'SERIES05D1', ?)",
                GROUP, CREATED);
        member(UUID.randomUUID(), "OWNER", CREATED);
        member(UUID.randomUUID(), "MEMBER", CREATED.plusHours(2));
        member(UUID.randomUUID(), "MEMBER", CREATED.plusDays(1));

        AdminGroupSeries series = seriesService.series(DAY, DAY.plusDays(1), StatsGrain.DAY);

        assertThat(series.days()).extracting(AdminGroupSeries.Day::created).containsExactly(1L, 0L);
        assertThat(series.days()).extracting(AdminGroupSeries.Day::joins).containsExactly(1L, 1L);
        assertThat(series.sizes()).extracting(AdminGroupSeries.Size::members).contains("2-3");
    }

    @Test
    void perHour_theGroupAndItsJoinsFallInTheirHours() {
        jdbcTemplate.update("insert into groups (id, name, invite_code, created_at) values (?, 'Series', 'SERIES05D1', ?)",
                GROUP, CREATED);
        member(UUID.randomUUID(), "OWNER", CREATED);
        member(UUID.randomUUID(), "MEMBER", CREATED.plusHours(2));

        AdminGroupSeries series = seriesService.series(DAY, DAY, StatsGrain.HOUR);

        assertThat(series.grain()).isEqualTo(StatsGrain.HOUR);
        assertThat(series.days()).hasSize(24);
        assertThat(series.days().get(10).start()).isEqualTo(LocalDateTime.of(2020, 3, 10, 10, 0));
        assertThat(series.days().get(10).created()).isEqualTo(1);
        assertThat(series.days().get(12).joins()).isEqualTo(1);
    }

    private void member(UUID userId, String role, OffsetDateTime joinedAt) {
        jdbcTemplate.update("insert into group_members (group_id, user_id, role, joined_at) values (?, ?, ?, ?)",
                GROUP, userId, role, joinedAt);
    }
}
