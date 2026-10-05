package com.typer.football.internal.sync;

import com.typer.football.internal.client.dto.common.LeagueRef;
import com.typer.football.internal.client.dto.fixture.FixtureDto;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SeasonTeamResultsTest {

    private static FixtureDto played(String round, String day, long home, Boolean homeWon, long away, Boolean awayWon) {
        return new FixtureDto(
                new FixtureDto.Fixture(1L, null, null, OffsetDateTime.parse(day + "T20:00:00Z"), null, null, null,
                        new FixtureDto.Status("Match Finished", "FT", 90, null)),
                new LeagueRef(2L, "Cup", null, null, null, 2025, round),
                new FixtureDto.Teams(new FixtureDto.Team(home, null, null, homeWon),
                        new FixtureDto.Team(away, null, null, awayWon)),
                null, null);
    }

    @Test
    void eachTeamReachesTheLastRoundItPlayedAndTheFinalAndThirdPlaceMatchHandOutPlaces() {
        List<SeasonTeamResults.Result> results = SeasonTeamResults.of(List.of(
                played("League Stage - 8", "2025-01-29", 1, true, 5, false),
                played("Quarter-finals", "2025-04-10", 1, true, 6, false),
                played("Semi-finals", "2025-05-01", 1, true, 3, false),
                played("Semi-finals", "2025-05-02", 2, true, 4, false),
                played("3rd Place Final", "2025-05-30", 3, false, 4, true),
                played("Final", "2025-05-31", 1, null, 2, true)));

        assertThat(results).containsExactly(
                new SeasonTeamResults.Result(1, "FINAL", null, 2),
                new SeasonTeamResults.Result(2, "FINAL", null, 1),
                new SeasonTeamResults.Result(3, "SEMI_FINALS", null, 4),
                new SeasonTeamResults.Result(4, "SEMI_FINALS", null, 3),
                new SeasonTeamResults.Result(5, "LEAGUE_PHASE", null, null),
                new SeasonTeamResults.Result(6, "QUARTER_FINALS", null, null));
    }

    @Test
    void anEarlyDomesticCupRoundKeepsTheProvidersName() {
        assertThat(SeasonTeamResults.of(List.of(played("2nd Round", "2025-09-01", 7, false, 8, true))))
                .contains(new SeasonTeamResults.Result(7, "OTHER", "2nd Round", null));
    }
}
