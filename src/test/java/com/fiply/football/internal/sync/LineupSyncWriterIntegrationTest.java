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

    private static final long FIXTURE = 966001L;

    @Autowired
    LineupSyncWriter lineupWriter;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void seed() {
        jdbcTemplate.update("""
                insert into leagues (id, api_id, name, type, country_name)
                overriding system value values (966001, 966001, 'Twice League', 'League', 'Testland')
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into seasons (id, league_id, year, start_date, end_date, current)
                overriding system value values (966001, 966001, 2026, date '2026-07-01', date '2027-05-31', true)
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into teams (id, api_id, name, code)
                overriding system value values (966001, 966001, 'Mike FC', 'MIK'), (966002, 966002, 'November FC', 'NOV')
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, api_status, status,
                                      round, created_at, updated_at)
                overriding system value values (?, ?, 966001, 966001, 966002, timestamptz '2026-08-27 19:00:00+00',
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
        jdbcTemplate.update("delete from seasons where id = 966001");
        jdbcTemplate.update("delete from leagues where id = 966001");
        jdbcTemplate.update("delete from players where team_id in (966001, 966002)");
        jdbcTemplate.update("delete from teams where id in (966001, 966002)");
    }

    private static LineupDto.PlayerSlot slot(long id, String name, int number, String pos) {
        return slot(id, name, number, pos, null);
    }

    private static LineupDto.PlayerSlot slot(Long id, String name, int number, String pos, String grid) {
        return new LineupDto.PlayerSlot(new LineupDto.PlayerSlot.Player(id, name, number, pos, grid));
    }

    @Test
    void aPlayerTheProviderListsTwiceIsStoredOnceAsAStarter() {
        LineupDto lineup = new LineupDto(new LineupDto.Team(966001L, "Mike FC", null),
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

    @Test
    void aCorrectedLineUpReplacesTheStoredOneWithTheSamePlayersInNewPlaces() {
        lineupWriter.upsertLineups(FIXTURE, List.of(new LineupDto(new LineupDto.Team(966001L, "Mike FC", null),
                "4-3-3",
                List.of(slot(57225L, "K. Keeper", 1, "G", "1:1"), slot(57224L, "D. Twice", 8, "M", "3:2")),
                List.of(slot(57226L, "S. Sub", 14, "F", null)),
                null)));

        lineupWriter.upsertLineups(FIXTURE, List.of(new LineupDto(new LineupDto.Team(966001L, "Mike FC", null),
                "3-4-2-1",
                List.of(slot(57225L, "K. Keeper", 1, "G", "1:1"), slot(57224L, "D. Twice", 8, "M", "2:2"),
                        slot(null, "L. Unknown", 6, "M", "3:1")),
                List.of(slot(57226L, "S. Sub", 14, "F", null), slot(null, "H. Youngster", 30, "D", null)),
                null)));

        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                select p.player_name, p.player_api_id, p.grid, l.formation from fixture_lineup_players p
                join fixture_lineups l on l.id = p.lineup_id
                where l.fixture_id = ? order by p.player_name
                """, FIXTURE);
        assertThat(rows).extracting(row -> row.get("player_name"))
                .containsExactly("D. Twice", "H. Youngster", "K. Keeper", "L. Unknown", "S. Sub");
        assertThat(rows.get(0).get("grid")).isEqualTo("2:2");
        assertThat(rows.get(1).get("player_api_id")).isNull();
        assertThat(rows.get(0).get("formation")).isEqualTo("3-4-2-1");
    }
}
