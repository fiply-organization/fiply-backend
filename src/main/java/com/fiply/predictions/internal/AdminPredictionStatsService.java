package com.fiply.predictions.internal;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class AdminPredictionStatsService {

    private static final int STATS_DAYS = 30;

    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    @Value("${app.display-zone:Europe/Warsaw}")
    private String displayZone;

    @Transactional(readOnly = true)
    public AdminPredictionStats stats() {
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of(displayZone)));
        LocalDate first = today.minusDays(STATS_DAYS - 1L);
        Map<LocalDate, AdminPredictionStats.Day> perDay = new HashMap<>();
        jdbcTemplate.query("""
                        select (created_at at time zone ?)::date as day,
                               count(*) filter (where scope = 'MATCH') as match_bets,
                               count(*) filter (where scope = 'SEASON') as season_picks
                        from user_predictions
                        where (created_at at time zone ?)::date >= ?
                        group by 1
                        """,
                row -> {
                    LocalDate day = row.getObject("day", LocalDate.class);
                    perDay.put(day, new AdminPredictionStats.Day(day, row.getLong("match_bets"),
                            row.getLong("season_picks")));
                }, displayZone, displayZone, first);
        List<AdminPredictionStats.Day> days = Stream.iterate(first, day -> !day.isAfter(today), day -> day.plusDays(1))
                .map(day -> perDay.getOrDefault(day, new AdminPredictionStats.Day(day, 0, 0)))
                .toList();
        return jdbcTemplate.queryForObject("""
                        select count(*) filter (where scope = 'MATCH') as match_bets,
                               count(*) filter (where scope = 'SEASON') as season_picks,
                               count(distinct user_id) filter (where created_at >= now() - interval '7 days' or (result = 'PENDING' and updated_at >= now() - interval '7 days'))
                                   as active_7,
                               count(distinct user_id) filter (where created_at >= now() - interval '30 days' or (result = 'PENDING' and updated_at >= now() - interval '30 days'))
                                   as active_30,
                               count(distinct fixture_api_id) filter (where scope = 'MATCH' and result = 'PENDING'
                                   and held_at is null and kickoff_at < now() - interval '3 hours') as stuck_matches,
                               count(*) filter (where scope = 'MATCH' and result = 'PENDING'
                                   and held_at is null and kickoff_at < now() - interval '3 hours') as stuck_bets,
                               count(*) filter (where result = 'PENDING' and held_at is not null) as held,
                               count(*) filter (where result = 'VOID' and settled_at >= now() - interval '30 days')
                                   as void_30,
                               count(*) filter (where scope = 'SEASON' and result = 'PENDING') as season_pending
                        from user_predictions
                        """,
                (row, rowNum) -> new AdminPredictionStats(row.getLong("match_bets"), row.getLong("season_picks"),
                        row.getLong("active_7"), row.getLong("active_30"), row.getLong("stuck_matches"),
                        row.getLong("stuck_bets"), row.getLong("held"), row.getLong("void_30"),
                        row.getLong("season_pending"), days));
    }
}
