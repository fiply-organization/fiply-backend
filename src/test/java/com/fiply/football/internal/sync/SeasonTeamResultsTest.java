package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.dto.common.GoalsDto;
import com.fiply.football.internal.client.dto.common.LeagueRef;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SeasonTeamResultsTest {

    private static FixtureDto played(String round, String day, long home, Boolean homeWon, long away, Boolean awayWon) {
        return new FixtureDto(
                new FixtureDto.Fixture(1L, OffsetDateTime.parse(day + "T20:00:00Z"),
                        new FixtureDto.Status("FT", 90, null)),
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
    void aRoundOf32AfterTheLeaguePhaseIsThePlayOffButInATournamentItIsNot() {
        List<SeasonTeamResults.Result> europe = SeasonTeamResults.of(List.of(
                played("League Stage - 8", "2026-01-28", 1, true, 2, false),
                played("Round of 32", "2026-02-17", 1, true, 2, false)));
        List<SeasonTeamResults.Result> worldCup = SeasonTeamResults.of(List.of(
                played("Group A - 3", "2026-06-24", 1, true, 2, false),
                played("Round of 32", "2026-06-28", 1, true, 2, false)));

        assertThat(europe).extracting(SeasonTeamResults.Result::stage).containsOnly("PLAY_OFF");
        assertThat(worldCup).extracting(SeasonTeamResults.Result::stage).containsOnly("ROUND_OF_32");
    }

    @Test
    void nationsLeagueTiersAreTheGroupStageAndTheirPlayOffsAreNotAKnockoutRun() {
        List<SeasonTeamResults.Result> results = SeasonTeamResults.of(List.of(
                played("League A - 6", "2024-11-18", 1, true, 2, false),
                played("League B - 6", "2024-11-18", 3, true, 4, false),
                played("Quarter-finals", "2025-03-23", 1, true, 5, false),
                played("Play-offs A/B", "2025-03-23", 2, false, 3, true)));

        assertThat(results).containsExactly(
                new SeasonTeamResults.Result(1, "QUARTER_FINALS", null, null),
                new SeasonTeamResults.Result(2, "GROUP_STAGE", null, null),
                new SeasonTeamResults.Result(3, "GROUP_STAGE", null, null),
                new SeasonTeamResults.Result(4, "GROUP_STAGE", null, null),
                new SeasonTeamResults.Result(5, "QUARTER_FINALS", null, null));
    }

    @Test
    void onlyMatchesPlayedOutOnThePitchAreQueuedForCleanSheets() {
        FixtureDto awarded = new FixtureDto(
                new FixtureDto.Fixture(2L, OffsetDateTime.parse("2025-03-01T20:00:00Z"),
                        new FixtureDto.Status("AWD", null, null)),
                new LeagueRef(2L, "Cup", null, null, null, 2025, "Quarter-finals"),
                new FixtureDto.Teams(new FixtureDto.Team(1L, null, null, true), new FixtureDto.Team(2L, null, null, false)),
                new GoalsDto(3, 0), null);
        FixtureDto playedOut = new FixtureDto(
                new FixtureDto.Fixture(3L, OffsetDateTime.parse("2025-03-02T20:00:00Z"),
                        new FixtureDto.Status("FT", 90, null)),
                new LeagueRef(2L, "Cup", null, null, null, 2025, "Quarter-finals"),
                new FixtureDto.Teams(new FixtureDto.Team(4L, null, null, true), new FixtureDto.Team(5L, null, null, false)),
                new GoalsDto(1, 0), null);

        assertThat(SeasonTeamResults.withLineups(List.of(awarded, playedOut)))
                .as("an awarded match has no line-ups to fetch, and a 3:0 on paper is not a clean sheet")
                .containsExactly(new SeasonTeamResults.PlayedMatch(3L, 4L, 5L, 1, 0));
    }

    private static FixtureDto scored(String round, String day, long home, int homeGoals, Boolean homeWon,
                                     long away, int awayGoals, Boolean awayWon) {
        return new FixtureDto(
                new FixtureDto.Fixture(1L, OffsetDateTime.parse(day + "T20:00:00Z"),
                        new FixtureDto.Status("FT", 90, null)),
                new LeagueRef(2L, "Cup", null, null, null, 2025, round),
                new FixtureDto.Teams(new FixtureDto.Team(home, null, null, homeWon),
                        new FixtureDto.Team(away, null, null, awayWon)),
                new GoalsDto(homeGoals, awayGoals), null);
    }

    @Test
    void aTwoLeggedFinalIsWonOnAggregateNotByTheSecondLeg() {
        List<SeasonTeamResults.Result> results = SeasonTeamResults.of(List.of(
                scored("Final", "2025-05-01", 1, 3, true, 2, 0, false),
                scored("Final", "2025-05-08", 2, 1, true, 1, 0, false)));

        assertThat(results).containsExactly(
                new SeasonTeamResults.Result(1, "FINAL", null, 1),
                new SeasonTeamResults.Result(2, "FINAL", null, 2));
    }

    @Test
    void aKnockoutRoundBeforeTheTableStageIsQualifyingNotADeepRun() {
        List<SeasonTeamResults.Result> results = SeasonTeamResults.of(List.of(
                played("Play-offs", "2024-08-27", 7, true, 8, false),
                played("League Stage - 1", "2024-09-17", 7, true, 9, false)));

        assertThat(results)
                .as("the loser of a qualifying play-off never reached the league phase")
                .contains(new SeasonTeamResults.Result(8, "QUALIFYING", "Play-offs", null),
                        new SeasonTeamResults.Result(7, "LEAGUE_PHASE", null, null));
    }

    @Test
    void anEarlyDomesticCupRoundKeepsTheProvidersName() {
        assertThat(SeasonTeamResults.of(List.of(played("2nd Round", "2025-09-01", 7, false, 8, true))))
                .contains(new SeasonTeamResults.Result(7, "OTHER", "2nd Round", null));
    }
}
