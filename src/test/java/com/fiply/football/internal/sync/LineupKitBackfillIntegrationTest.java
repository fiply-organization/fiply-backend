package com.fiply.football.internal.sync;

import com.fiply.IntegrationTest;
import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.dto.fixture.LineupDto;
import com.fiply.football.internal.domain.FixtureRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class LineupKitBackfillIntegrationTest {

    private static final long OLDER = 940001L;
    private static final long NEWER = 940002L;
    private static final long CHECKED = 940003L;
    private static final long BEFORE_KICKOFF = 940004L;
    private static final long LIVE = 940005L;
    private static final long KIT_FOUND = 940006L;
    private static final long DAY_AFTER = 940007L;

    @Autowired
    FixtureRepository fixtureRepository;

    @Autowired
    LineupSyncWriter lineupWriter;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void seed() {
        jdbcTemplate.update("""
                insert into leagues (id, api_id, name, type, country_name)
                overriding system value values (940001, 940001, 'Kit League', 'League', 'Testland')
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into seasons (id, league_id, year, start_date, end_date, current)
                overriding system value values (940001, 940001, 2026, date '2026-08-01', date '2027-05-31', true)
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into teams (id, api_id, name, code)
                overriding system value values (940001, 940001, 'Kilo FC', 'KIL'), (940002, 940002, 'Lima FC', 'LIM')
                on conflict (id) do nothing
                """);
        finished(OLDER, "2026-10-01 19:00:00+00");
        finished(NEWER, "2026-10-08 19:00:00+00");
        finished(CHECKED, "2026-10-09 19:00:00+00");
        lineup(OLDER, 940001, null);
        lineup(NEWER, 940001, null);
        lineup(NEWER, 940002, null);
        lineup(CHECKED, 940001, "2026-10-14 00:00:00+00");
        finished(DAY_AFTER, "2026-10-14 19:00:00+00");
        lineup(DAY_AFTER, 940001, "2026-10-15 15:00:00+00");
        finished(BEFORE_KICKOFF, "2026-10-11 19:00:00+00");
        lineup(BEFORE_KICKOFF, 940001, "2026-10-11 18:35:00+00");
        live(LIVE, "2026-10-12 19:00:00+00");
        lineup(LIVE, 940001, "2026-10-12 18:35:00+00");
        finished(KIT_FOUND, "2026-10-13 19:00:00+00");
        lineup(KIT_FOUND, 940001, "2026-10-13 18:35:00+00");
        jdbcTemplate.update("update fixture_lineups set outfield_shirt_color = '#DA291C' where fixture_id = ?", KIT_FOUND);
        jdbcTemplate.update("""
                insert into fixture_lineup_players (lineup_id, player_api_id, player_name, shirt_number, position, starter)
                select id, 7001, 'Garcia', 1, 'G', true from fixture_lineups where fixture_id = ? and team_id = 940001
                on conflict do nothing
                """, NEWER);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("""
                delete from fixture_lineup_players
                where lineup_id in (select id from fixture_lineups where fixture_id between 940001 and 940007)
                """);
        jdbcTemplate.update("delete from fixture_lineups where fixture_id between 940001 and 940007");
        jdbcTemplate.update("delete from fixtures where id between 940001 and 940007");
        jdbcTemplate.update("delete from seasons where id = 940001");
        jdbcTemplate.update("delete from leagues where id = 940001");
        jdbcTemplate.update("delete from teams where id in (940001, 940002)");
    }

    private void finished(long id, String kickoff) {
        jdbcTemplate.update("""
                insert into fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, api_status, status,
                                      round, created_at, updated_at)
                overriding system value values (?, ?, 940001, 940001, 940002, ?::timestamptz, 'FT', 'FINISHED',
                                                'Regular Season - 1', now(), now())
                on conflict (id) do nothing
                """, id, id, kickoff);
    }

    private void live(long id, String kickoff) {
        jdbcTemplate.update("""
                insert into fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, api_status, status,
                                      round, created_at, updated_at)
                overriding system value values (?, ?, 940001, 940001, 940002, ?::timestamptz, '2H', 'LIVE',
                                                'Regular Season - 1', now(), now())
                on conflict (id) do nothing
                """, id, id, kickoff);
    }

    private void lineup(long fixtureId, long teamId, String kitCheckedAt) {
        jdbcTemplate.update("""
                insert into fixture_lineups (fixture_id, team_id, kit_checked_at, updated_at)
                values (?, ?, ?::timestamptz, now())
                on conflict do nothing
                """, fixtureId, teamId, kitCheckedAt);
    }

    private List<Long> ours() {
        return fixtureRepository.findWithUncheckedKits(FixtureStatus.FINISHED, Limit.of(10_000)).stream()
                .filter(apiId -> apiId >= OLDER && apiId <= DAY_AFTER)
                .toList();
    }

    private static LineupDto lineup(long teamApiId, String shirt) {
        return new LineupDto(new LineupDto.Team(teamApiId, null, null, new LineupDto.Colors(
                new LineupDto.Kit(shirt, "ffffff", shirt), new LineupDto.Kit("1a1a1a", "ffffff", "1a1a1a"))),
                null, List.of(), List.of(), null);
    }

    @Test
    void matchesWithAnUncheckedLineUpOrOneCheckedWithoutKitWithinFourDaysAreQueuedNewestFirstAndOnce() {
        assertThat(ours()).containsExactly(DAY_AFTER, BEFORE_KICKOFF, NEWER, OLDER);
    }

    @Test
    void recordingKitsFillsTheColoursKeepsThePlayersAndTakesTheMatchOffTheQueue() {
        lineupWriter.recordKits(NEWER, List.of(lineup(940001L, "da291c"), lineup(940002L, "c8102e")));

        Map<String, Object> home = jdbcTemplate.queryForMap("""
                select outfield_shirt_color, goalkeeper_shirt_color, kit_checked_at from fixture_lineups
                where fixture_id = ? and team_id = 940001
                """, NEWER);
        assertThat(home.get("outfield_shirt_color")).isEqualTo("#DA291C");
        assertThat(home.get("goalkeeper_shirt_color")).isEqualTo("#1A1A1A");
        assertThat(home.get("kit_checked_at")).isNotNull();
        assertThat(jdbcTemplate.queryForObject("""
                select count(*) from fixture_lineup_players p join fixture_lineups l on l.id = p.lineup_id
                where l.fixture_id = ?
                """, Integer.class, NEWER)).isEqualTo(1);
        assertThat(ours()).containsExactly(DAY_AFTER, BEFORE_KICKOFF, OLDER);
    }
}
