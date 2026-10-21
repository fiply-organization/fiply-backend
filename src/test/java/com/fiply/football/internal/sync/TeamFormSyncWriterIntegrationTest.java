package com.fiply.football.internal.sync;

import com.fiply.IntegrationTest;
import com.fiply.football.internal.client.dto.common.GoalsDto;
import com.fiply.football.internal.client.dto.common.LeagueRef;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.domain.TeamFormMatch;
import com.fiply.football.internal.domain.TeamFormMatchRepository;
import com.fiply.football.internal.domain.TeamFormSyncRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class TeamFormSyncWriterIntegrationTest {

    private static final long BENFICA = 990401L;
    private static final long PORTO = 990402L;
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-10-21T12:00:00Z");

    @Autowired
    TeamFormSyncWriter writer;

    @Autowired
    TeamFormMatchRepository matchRepository;

    @Autowired
    TeamFormSyncRepository syncRepository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from team_form_matches where fixture_api_id between 990400 and 990499");
        jdbcTemplate.update("delete from team_form_syncs where team_api_id in (?, ?)", BENFICA, PORTO);
    }

    private static FixtureDto match(long apiId, String leagueName, long homeApiId, long awayApiId,
                                    int goalsHome, int goalsAway, String day) {
        return new FixtureDto(
                new FixtureDto.Fixture(apiId, OffsetDateTime.parse(day + "T19:00:00Z"),
                        new FixtureDto.Status("FT", 90, null)),
                new LeagueRef(94L, leagueName, null, "https://media.api-sports.io/football/leagues/94.png",
                        null, 2026, null),
                new FixtureDto.Teams(new FixtureDto.Team(homeApiId, "team " + homeApiId, "home.png", null),
                        new FixtureDto.Team(awayApiId, "team " + awayApiId, "away.png", null)),
                new GoalsDto(goalsHome, goalsAway),
                null);
    }

    @Test
    void aSecondFetchReplacesTheTeamsMatchesAndBothTeamsCanKeepTheSameMatch() {
        FixtureDto derby = match(990411L, "Primeira Liga", BENFICA, PORTO, 2, 1, "2026-10-05");
        assertThat(writer.replaceMatches(BENFICA, List.of(
                derby,
                match(990412L, "Friendlies Clubs", BENFICA, 990403L, 0, 0, "2026-07-30"),
                match(990413L, "Primeira Liga", 990404L, BENFICA, 0, 3, "2026-09-28")), NOW)).isEqualTo(2);
        assertThat(writer.replaceMatches(PORTO, List.of(derby), NOW)).isEqualTo(1);

        assertThat(writer.replaceMatches(BENFICA, List.of(
                match(990414L, "Taca de Portugal", 990405L, BENFICA, 1, 1, "2026-10-18"),
                derby), NOW.plusDays(1))).isEqualTo(2);

        List<TeamFormMatch> benfica = matchRepository.findRecent(BENFICA, NOW.plusDays(2), Limit.of(5));
        assertThat(benfica).extracting(TeamFormMatch::getFixtureApiId).containsExactly(990414L, 990411L);
        assertThat(benfica.getLast().getAwayTeamName()).isEqualTo("team " + PORTO);
        assertThat(benfica.getLast().getLeagueLogo()).endsWith("/94.png");
        assertThat(matchRepository.findRecentInLeague(BENFICA, 94L, NOW.plusDays(2), Limit.of(5))).hasSize(2);
        assertThat(matchRepository.findRecent(PORTO, NOW.plusDays(2), Limit.of(5)))
                .extracting(TeamFormMatch::getFixtureApiId).containsExactly(990411L);
        assertThat(syncRepository.findByTeamApiId(BENFICA)).get()
                .satisfies(sync -> assertThat(sync.getSyncedAt()).isAtSameInstantAs(NOW.plusDays(1)));
    }
}
