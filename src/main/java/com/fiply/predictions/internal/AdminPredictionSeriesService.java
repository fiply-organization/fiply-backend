package com.fiply.predictions.internal;

import com.fiply.predictions.internal.port.FixturePort;
import com.fiply.predictions.internal.port.UserDirectoryPort;
import com.fiply.shared.StatsGrain;
import com.fiply.shared.StatsRange;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminPredictionSeriesService {

    private static final String CREATED_IN_RANGE = """
             created_at >= (?::date)::timestamp at time zone ?
             and created_at < (?::date)::timestamp at time zone ?
            """;
    private static final String SETTLED_IN_RANGE = """
             settled_at >= (?::date)::timestamp at time zone ?
             and settled_at < (?::date)::timestamp at time zone ?
            """;
    private static final List<String> LEAD_TIMES = List.of("UNDER_1H", "UNDER_6H", "UNDER_24H", "UNDER_3D", "LONGER");

    private final JdbcTemplate jdbcTemplate;
    private final FixturePort fixturePort;
    private final UserDirectoryPort userDirectoryPort;
    private final Clock clock;

    @Value("${app.display-zone:Europe/Warsaw}")
    private String displayZone;

    @Transactional(readOnly = true)
    public AdminPredictionSeries series(LocalDate from, LocalDate to, StatsGrain grain) {
        ZoneId zone = ZoneId.of(displayZone);
        StatsRange range = StatsRange.of(from, to, LocalDate.now(clock.withZone(zone)));
        StatsGrain used = grain.within(range);
        long players = Objects.requireNonNull(jdbcTemplate.queryForObject(
                "select count(distinct user_id) from user_predictions where" + CREATED_IN_RANGE, Long.class,
                params(range, false)));
        return new AdminPredictionSeries(range.from(), range.to(), used, players, days(range, used, zone),
                betTypes(range), outcomes(range),
                competitions(range), topPlayers(range), topFixtures(range),
                buckets("extract(hour from created_at at time zone ?)::int", 24, 0, range),
                buckets("extract(isodow from created_at at time zone ?)::int", 7, 1, range),
                leadTimes(range));
    }

    private List<AdminPredictionSeries.Day> days(StatsRange range, StatsGrain grain, ZoneId zone) {
        Map<LocalDateTime, long[]> placed = new HashMap<>();
        jdbcTemplate.query("""
                        select date_trunc(?, created_at at time zone ?) as slot,
                               count(*) filter (where scope = 'MATCH') as match_bets,
                               count(*) filter (where scope = 'SEASON') as season_picks,
                               count(distinct user_id) as players
                        from user_predictions
                        where""" + CREATED_IN_RANGE + " group by 1",
                row -> {
                    placed.put(row.getObject("slot", LocalDateTime.class), new long[]{
                            row.getLong("match_bets"), row.getLong("season_picks"), row.getLong("players")});
                }, slotParams(range, grain));
        Map<LocalDateTime, Long> newcomers = new HashMap<>();
        jdbcTemplate.query("""
                        select date_trunc(?, first_at at time zone ?) as slot, count(*) as players
                        from (select user_id, min(created_at) as first_at from user_predictions group by user_id) firsts
                        where first_at >= (?::date)::timestamp at time zone ?
                          and first_at < (?::date)::timestamp at time zone ?
                        group by 1
                        """,
                row -> {
                    newcomers.put(row.getObject("slot", LocalDateTime.class), row.getLong("players"));
                }, slotParams(range, grain));
        Map<LocalDateTime, long[]> settled = new HashMap<>();
        jdbcTemplate.query("""
                        select date_trunc(?, settled_at at time zone ?) as slot,
                               count(*) filter (where result in ('WON', 'LOST')) as settled,
                               count(*) filter (where result = 'WON') as won,
                               coalesce(sum(global_points), 0) as points
                        from user_predictions
                        where""" + SETTLED_IN_RANGE + " group by 1",
                row -> {
                    settled.put(row.getObject("slot", LocalDateTime.class), new long[]{
                            row.getLong("settled"), row.getLong("won"), row.getLong("points")});
                }, slotParams(range, grain));
        long[] none = new long[3];
        return grain.slots(range, zone, clock.instant()).stream().map(slot -> {
            long[] p = placed.getOrDefault(slot, none);
            long[] s = settled.getOrDefault(slot, none);
            return new AdminPredictionSeries.Day(slot.toLocalDate(), slot, p[0], p[1], p[2],
                    newcomers.getOrDefault(slot, 0L), s[0], s[1], s[2]);
        }).toList();
    }

    private List<AdminPredictionSeries.BetTypeRow> betTypes(StatsRange range) {
        return jdbcTemplate.query("""
                        select coalesce(bet_type, 'SEASON') as bet_type, count(*) as bets,
                               count(*) filter (where result in ('WON', 'LOST')) as settled,
                               count(*) filter (where result = 'WON') as won,
                               coalesce(sum(global_points), 0) as points
                        from user_predictions
                        where""" + CREATED_IN_RANGE + " group by 1 order by 2 desc",
                (row, rowNum) -> new AdminPredictionSeries.BetTypeRow(row.getString("bet_type"), row.getLong("bets"),
                        row.getLong("settled"), row.getLong("won"), row.getLong("points")),
                params(range, false));
    }

    private List<AdminPredictionSeries.OutcomeRow> outcomes(StatsRange range) {
        return jdbcTemplate.query("""
                        select outcome, count(*) as bets
                        from user_predictions
                        where outcome is not null and""" + SETTLED_IN_RANGE + " group by 1 order by 2 desc",
                (row, rowNum) -> new AdminPredictionSeries.OutcomeRow(row.getString("outcome"), row.getLong("bets")),
                params(range, false));
    }

    private List<AdminPredictionSeries.CompetitionRow> competitions(StatsRange range) {
        return jdbcTemplate.query("""
                        select coalesce(fixture_league_api_id, league_api_id) as league_api_id, count(*) as bets,
                               count(distinct user_id) as players, coalesce(sum(global_points), 0) as points
                        from user_predictions
                        where""" + CREATED_IN_RANGE + " group by 1 order by 2 desc limit 20",
                (row, rowNum) -> new AdminPredictionSeries.CompetitionRow(row.getLong("league_api_id"),
                        row.getLong("bets"), row.getLong("players"), row.getLong("points")),
                params(range, false));
    }

    private List<AdminPredictionSeries.PlayerRow> topPlayers(StatsRange range) {
        record Raw(UUID userId, long settled, long won, long points) {
        }
        List<Raw> rows = jdbcTemplate.query("""
                        select user_id, count(*) filter (where result in ('WON', 'LOST')) as settled,
                               count(*) filter (where result = 'WON') as won,
                               coalesce(sum(global_points), 0) as points
                        from user_predictions
                        where""" + SETTLED_IN_RANGE + " group by 1 order by 4 desc, 3 desc limit 20",
                (row, rowNum) -> new Raw(row.getObject("user_id", UUID.class), row.getLong("settled"),
                        row.getLong("won"), row.getLong("points")),
                params(range, false));
        Map<UUID, UserDirectoryPort.PlayerProfile> profiles = rows.isEmpty() ? Map.of()
                : userDirectoryPort.profiles(rows.stream().map(Raw::userId).toList());
        return rows.stream().map(row -> {
            UserDirectoryPort.PlayerProfile profile = profiles.get(row.userId());
            return new AdminPredictionSeries.PlayerRow(row.userId(), profile == null ? null : profile.login(),
                    row.settled(), row.won(), row.points());
        }).toList();
    }

    private List<AdminPredictionSeries.FixtureRow> topFixtures(StatsRange range) {
        record Raw(long fixtureApiId, long leagueApiId, long bets, long players) {
        }
        List<Raw> rows = jdbcTemplate.query("""
                        select fixture_api_id, min(fixture_league_api_id) as league_api_id, count(*) as bets,
                               count(distinct user_id) as players
                        from user_predictions
                        where scope = 'MATCH'
                          and kickoff_at >= (?::date)::timestamp at time zone ?
                          and kickoff_at < (?::date)::timestamp at time zone ?
                        group by 1 order by 3 desc limit 15
                        """,
                (row, rowNum) -> new Raw(row.getLong("fixture_api_id"), row.getLong("league_api_id"),
                        row.getLong("bets"), row.getLong("players")),
                params(range, false));
        Map<Long, FixturePort.FixtureListItem> fixtures = rows.isEmpty() ? Map.of()
                : fixturePort.listFixtures(rows.stream().map(Raw::fixtureApiId).toList()).stream()
                        .collect(Collectors.toMap(FixturePort.FixtureListItem::apiId, Function.identity(),
                                (first, second) -> first));
        return rows.stream().map(row -> {
            FixturePort.FixtureListItem fixture = fixtures.get(row.fixtureApiId());
            return new AdminPredictionSeries.FixtureRow(row.fixtureApiId(), row.leagueApiId(),
                    fixture == null ? null : fixture.home().name(), fixture == null ? null : fixture.away().name(),
                    fixture == null ? null : fixture.kickoffAt(), row.bets(), row.players());
        }).toList();
    }

    private List<Long> buckets(String expression, int size, int first, StatsRange range) {
        long[] counts = new long[size];
        jdbcTemplate.query("select " + expression + " as bucket, count(*) as bets from user_predictions where"
                        + CREATED_IN_RANGE + " group by 1",
                row -> {
                    counts[row.getInt("bucket") - first] = row.getLong("bets");
                }, params(range, true));
        return Arrays.stream(counts).boxed().toList();
    }

    private List<AdminPredictionSeries.LeadTimeRow> leadTimes(StatsRange range) {
        Map<String, Long> counts = new HashMap<>();
        jdbcTemplate.query("""
                        select case when kickoff_at - created_at < interval '1 hour' then 'UNDER_1H'
                                    when kickoff_at - created_at < interval '6 hours' then 'UNDER_6H'
                                    when kickoff_at - created_at < interval '24 hours' then 'UNDER_24H'
                                    when kickoff_at - created_at < interval '3 days' then 'UNDER_3D'
                                    else 'LONGER' end as bucket,
                               count(*) as bets
                        from user_predictions
                        where scope = 'MATCH' and""" + CREATED_IN_RANGE + " group by 1",
                row -> {
                    counts.put(row.getString("bucket"), row.getLong("bets"));
                }, params(range, false));
        return LEAD_TIMES.stream()
                .map(bucket -> new AdminPredictionSeries.LeadTimeRow(bucket, counts.getOrDefault(bucket, 0L)))
                .toList();
    }

    private Object[] slotParams(StatsRange range, StatsGrain grain) {
        List<Object> values = new ArrayList<>();
        values.add(grain.unit());
        values.addAll(Arrays.asList(params(range, true)));
        return values.toArray();
    }

    private Object[] params(StatsRange range, boolean zoneFirst) {
        List<Object> values = new ArrayList<>();
        if (zoneFirst) {
            values.add(displayZone);
        }
        values.add(range.from());
        values.add(displayZone);
        values.add(range.endExclusive());
        values.add(displayZone);
        return values.toArray();
    }
}
