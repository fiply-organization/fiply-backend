package com.fiply.football.internal.sync;

import com.fiply.IntegrationTest;
import com.fiply.football.FootballApi;
import com.fiply.football.PlayerCandidate;
import com.fiply.football.internal.client.dto.common.TeamRef;
import com.fiply.football.internal.client.dto.fixture.LineupDto;
import com.fiply.football.internal.client.dto.player.SquadDto;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class SquadMembershipIntegrationTest {

    private static final long CLUB = 990201L;
    private static final long NATION = 990202L;
    private static final long CLUB_RIVAL = 990203L;
    private static final long NATION_RIVAL = 990204L;
    private static final long WONDERKID = 990211L;
    private static final long CLUB_ONLY = 990212L;
    private static final long LEFT_THE_CLUB = 990213L;
    private static final long FIRST_CALL_UP = 990214L;
    private static final long LINEUP_FIXTURE = 990203L;

    @Autowired
    ReferenceSyncWriter writer;

    @Autowired
    LineupSyncWriter lineupWriter;

    @Autowired
    FootballApi footballApi;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void givenAClubAndANationPlayingThisWeek() {
        jdbcTemplate.update("""
                insert into leagues (id, api_id, name, type, country_name)
                overriding system value values (990201, 990201, 'Squad League', 'League', 'Testland')
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into seasons (id, league_id, year, start_date, end_date, current)
                overriding system value values (990201, 990201, 2026, current_date, current_date + 300, true)
                on conflict (id) do nothing
                """);
        for (long team : List.of(CLUB, NATION, CLUB_RIVAL, NATION_RIVAL)) {
            jdbcTemplate.update("""
                    insert into teams (id, api_id, name, national)
                    overriding system value values (?, ?, ?, ?)
                    on conflict (id) do nothing
                    """, team, team, "Team " + team, team == NATION || team == NATION_RIVAL);
        }
        fixture(990201L, CLUB, CLUB_RIVAL);
        fixture(990202L, NATION, NATION_RIVAL);
        fixture(LINEUP_FIXTURE, NATION, NATION_RIVAL);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from squad_members where team_id between 990201 and 990204");
        jdbcTemplate.update("""
                delete from fixture_lineup_players where lineup_id in
                    (select id from fixture_lineups where fixture_id between 990201 and 990209)
                """);
        jdbcTemplate.update("delete from fixture_lineups where fixture_id between 990201 and 990209");
        jdbcTemplate.update("delete from fixtures where id between 990201 and 990209");
        jdbcTemplate.update("delete from players where api_id between 990211 and 990219");
        jdbcTemplate.update("delete from teams where id between 990201 and 990204");
        jdbcTemplate.update("delete from seasons where id = 990201");
        jdbcTemplate.update("delete from leagues where id = 990201");
    }

    private void fixture(long id, long home, long away) {
        jdbcTemplate.update("""
                insert into fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, api_status,
                                      status, created_at, updated_at)
                overriding system value values (?, ?, 990201, ?, ?, now() + interval '3 days', 'NS', 'UPCOMING',
                                                now(), now())
                on conflict (id) do nothing
                """, id, id, home, away);
    }

    private static SquadDto squad(long team, SquadDto.SquadPlayer... players) {
        return new SquadDto(new TeamRef(team, "Team " + team, null), List.of(players));
    }

    private static SquadDto.SquadPlayer player(long apiId, int number) {
        return new SquadDto.SquadPlayer(apiId, "Player " + apiId, number, "Attacker", null);
    }

    private static List<Long> squadOf(List<PlayerCandidate> candidates, long team) {
        return candidates.stream().filter(c -> c.teamApiId() == team).map(PlayerCandidate::apiId).toList();
    }

    @Test
    void aCallUpToTheNationalTeamKeepsThePlayerInHisClubSquad() {
        writer.upsertSquad(squad(CLUB, player(WONDERKID, 19), player(CLUB_ONLY, 8)));
        writer.upsertSquad(squad(NATION, player(WONDERKID, 10)));

        List<PlayerCandidate> clubMatch = footballApi.fixtureSquads(990201L).orElseThrow();
        List<PlayerCandidate> nationMatch = footballApi.fixtureSquads(990202L).orElseThrow();

        assertThat(squadOf(clubMatch, CLUB))
                .as("syncing the national squad after the club's used to move him out of the club")
                .containsExactlyInAnyOrder(WONDERKID, CLUB_ONLY);
        assertThat(squadOf(nationMatch, NATION)).containsExactly(WONDERKID);
        assertThat(clubMatch).filteredOn(c -> c.apiId() == WONDERKID)
                .extracting(PlayerCandidate::shirtNumber).containsExactly(19);
        assertThat(nationMatch).filteredOn(c -> c.apiId() == WONDERKID)
                .extracting(PlayerCandidate::shirtNumber).containsExactly(10);
    }

    @Test
    void onceTheLineUpIsOutTheMatchDaySquadReplacesTheProvidersStaleSquadOfThatTeam() {
        writer.upsertSquad(squad(NATION, player(WONDERKID, 10), player(LEFT_THE_CLUB, 7)));
        writer.upsertSquad(squad(NATION_RIVAL, player(CLUB_ONLY, 8)));

        lineupWriter.upsertLineups(LINEUP_FIXTURE, List.of(new LineupDto(
                new LineupDto.Team(NATION, "Team " + NATION, null, null),
                "4-3-3",
                List.of(slot(FIRST_CALL_UP, "F. Newcomer", 17, "F")),
                List.of(slot(WONDERKID, "Player " + WONDERKID, 10, "M")),
                null)));

        List<PlayerCandidate> candidates = footballApi.fixtureSquads(LINEUP_FIXTURE).orElseThrow();

        assertThat(squadOf(candidates, NATION))
                .as("the provider's call-up list lags behind, the line-up is who actually plays")
                .containsExactlyInAnyOrder(FIRST_CALL_UP, WONDERKID);
        assertThat(squadOf(candidates, NATION_RIVAL))
                .as("a team without a line-up yet keeps its squad")
                .containsExactly(CLUB_ONLY);
        assertThat(candidates).filteredOn(c -> c.apiId() == FIRST_CALL_UP)
                .singleElement()
                .satisfies(c -> {
                    assertThat(c.name()).isEqualTo("F. Newcomer");
                    assertThat(c.position()).isEqualTo("Attacker");
                    assertThat(c.shirtNumber()).isEqualTo(17);
                });
        assertThat(jdbcTemplate.queryForObject("select name from players where api_id = ?", String.class,
                FIRST_CALL_UP))
                .as("a player first met in a line-up is kept, so his name reads on bets and results")
                .isEqualTo("F. Newcomer");
    }

    private static LineupDto.PlayerSlot slot(long apiId, String name, int number, String pos) {
        return new LineupDto.PlayerSlot(new LineupDto.PlayerSlot.Player(apiId, name, number, pos, null));
    }

    @Test
    void aPlayerMissingFromTheNextSquadLeavesItAndAnEmptyAnswerChangesNothing() {
        writer.upsertSquad(squad(CLUB, player(WONDERKID, 19), player(LEFT_THE_CLUB, 7)));
        writer.upsertSquad(squad(CLUB, player(WONDERKID, 19)));
        writer.upsertSquad(squad(CLUB));

        assertThat(jdbcTemplate.queryForList("""
                select p.api_id from squad_members m join players p on p.id = m.player_id
                where m.team_id = ?
                """, Long.class, CLUB))
                .as("an empty squad is missing data, not a club with no players")
                .containsExactly(WONDERKID);
    }
}
