package com.fiply.football.internal.sync;

import com.fiply.IntegrationTest;
import com.fiply.football.internal.client.dto.fixture.LineupDto;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class LineupSyncWriterIntegrationTest {

    private static final long FIXTURE = 950001L;

    @Autowired
    LineupSyncWriter lineupWriter;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void seed() {
        jdbcTemplate.update("""
                insert into leagues (id, api_id, name, type, country_name)
                overriding system value values (950001, 950001, 'Twice League', 'League', 'Testland')
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into seasons (id, league_id, year, start_date, end_date, current)
                overriding system value values (950001, 950001, 2026, date '2026-07-01', date '2027-05-31', true)
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into teams (id, api_id, name, code)
                overriding system value values (950001, 950001, 'Mike FC', 'MIK'), (950002, 950002, 'November FC', 'NOV')
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, api_status, status,
                                      round, created_at, updated_at)
                overriding system value values (?, ?, 950001, 950001, 950002, timestamptz '2026-08-27 19:00:00+00',
                                                'FT', 'FINISHED', 'Regular Season - 1', now(), now())
                on conflict (id) do nothing
                """, FIXTURE, FIXTURE);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("""
                delete from fixture_lineup_players
                where lineup_id in (select id from fixture_lineups where fixture_id = ?)
                """, FIXTURE);
        jdbcTemplate.update("delete from fixture_lineups where fixture_id = ?", FIXTURE);
        jdbcTemplate.update("delete from fixtures where id = ?", FIXTURE);
        jdbcTemplate.update("delete from seasons where id = 950001");
        jdbcTemplate.update("delete from leagues where id = 950001");
        jdbcTemplate.update("delete from teams where id in (950001, 950002)");
    }

    private static LineupDto.PlayerSlot slot(long id, String name, int number, String pos) {
        return new LineupDto.PlayerSlot(new LineupDto.PlayerSlot.Player(id, name, number, pos, null));
    }

    @Test
    void aPlayerTheProviderListsTwiceIsStoredOnceAsAStarter() {
        LineupDto lineup = new LineupDto(new LineupDto.Team(950001L, "Mike FC", null),
                "4-4-2",
                List.of(slot(57224L, "D. Twice", 8, "M"), slot(57225L, "K. Keeper", 1, "G")),
                List.of(slot(57224L, "D. Twice", 8, "M"), slot(57226L, "S. Sub", 14, "F")),
                null);

        lineupWriter.upsertLineups(FIXTURE, List.of(lineup));

        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                select p.player_api_id, p.starter from fixture_lineup_players p
                join fixture_lineups l on l.id = p.lineup_id
                where l.fixture_id = ? order by p.player_api_id
                """, FIXTURE);
        assertThat(rows).extracting(row -> ((Number) row.get("player_api_id")).longValue())
                .containsExactly(57224L, 57225L, 57226L);
        assertThat(rows.get(0).get("starter")).isEqualTo(true);
    }
}
