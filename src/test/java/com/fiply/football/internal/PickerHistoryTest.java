package com.fiply.football.internal;

import com.fiply.football.TeamCandidate;
import com.fiply.shared.game.SeasonMarketType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PickerHistoryTest {

    private static TeamCandidate team(String name, TeamCandidate.PastResult past) {
        return new TeamCandidate(name.hashCode(), name, null, null, null, "26/27", "25/26", past);
    }

    @Test
    void aLeagueGoesByLastSeasonsTableEvenForTeamsThatPlayedAPlayOffAfterIt() {
        List<TeamCandidate> teams = List.of(
                team("Third", new TeamCandidate.PastResult(3, "PLAY_OFF", null, null)),
                team("Champion", new TeamCandidate.PastResult(1, "REGULAR_SEASON", null, null)),
                team("Promoted", null));

        assertThat(PickerHistory.orderTeams(teams, SeasonMarketType.COMPETITION_WINNER, false))
                .extracting(TeamCandidate::name)
                .containsExactly("Champion", "Third", "Promoted");
    }

    @Test
    void aTeamOutInQualifyingRanksBelowEveryTeamThatPlayedTheTableStage() {
        List<TeamCandidate> teams = List.of(
                team("Qualifier", new TeamCandidate.PastResult(null, "QUALIFYING", "Play-offs", null)),
                team("Phase", new TeamCandidate.PastResult(30, "LEAGUE_PHASE", null, null)));

        assertThat(PickerHistory.orderTeams(teams, SeasonMarketType.COMPETITION_WINNER, true))
                .extracting(TeamCandidate::name)
                .containsExactly("Phase", "Qualifier");
    }

    @Test
    void aCupGoesByTheFinalThenByHowFarATeamGot() {
        List<TeamCandidate> teams = List.of(
                team("Quarter", new TeamCandidate.PastResult(3, "QUARTER_FINALS", null, null)),
                team("Absent", null),
                team("Runner", new TeamCandidate.PastResult(9, "FINAL", null, 2)),
                team("Phase", new TeamCandidate.PastResult(1, "LEAGUE_PHASE", null, null)),
                team("Winner", new TeamCandidate.PastResult(5, "FINAL", null, 1)));

        assertThat(PickerHistory.orderTeams(teams, SeasonMarketType.COMPETITION_WINNER, true))
                .extracting(TeamCandidate::name)
                .containsExactly("Winner", "Runner", "Quarter", "Phase", "Absent");
        assertThat(PickerHistory.orderTeams(teams, SeasonMarketType.LEAGUE_PHASE_WINNER, true))
                .extracting(TeamCandidate::name)
                .as("the league-phase markets read the previous league-phase table")
                .containsExactly("Phase", "Quarter", "Winner", "Runner", "Absent");
        assertThat(PickerHistory.orderTeams(teams, SeasonMarketType.LEAGUE_PHASE_LAST, true).getFirst().name())
                .isEqualTo("Absent");
    }
}
