package com.typer.football.internal;

import com.typer.IntegrationTest;
import com.typer.football.FootballApi;
import com.typer.football.PlayerCandidate;
import com.typer.football.TeamCandidate;
import com.typer.shared.game.SeasonMarketType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.jdbc.Sql;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@Sql("/db/previous-season-seed.sql")
class PreviousSeasonPickerIntegrationTest {

    private static final long LEAGUE = 910051L;
    private static final long ALPHA = 910051L;
    private static final long BETA = 910052L;
    private static final long GAMMA = 910053L;
    private static final long OLD_HAND = 910051L;
    private static final long EARLY_BIRD = 910052L;
    private static final long FRESH_FACE = 910053L;

    @Autowired
    FootballApi footballApi;

    @Test
    void scorersAreRankedAndLabelledByThePreviousSeasonBecausePicksCloseBeforeTheNewOneScores() {
        List<PlayerCandidate> scorers = footballApi.competitionPlayers(LEAGUE, null, SeasonMarketType.TOP_SCORER);

        assertThat(scorers).extracting(PlayerCandidate::apiId)
                .as("two goals this August do not outrank twenty last season")
                .containsExactly(OLD_HAND, EARLY_BIRD, FRESH_FACE);
        assertThat(scorers.getFirst().previousSeasonLabel()).isEqualTo("25/26");
        assertThat(scorers.getFirst().previousSeason().goals()).isEqualTo(20);
        assertThat(scorers.getFirst().previousSeason().cleanSheets())
                .as("no line-ups were collected for that season, so clean sheets are unknown, not zero")
                .isNull();
        assertThat(scorers.getLast().previousSeason())
                .as("a player new to the league has no line, and the label says there was a season to be in")
                .isNull();
        assertThat(scorers.getLast().previousSeasonLabel()).isEqualTo("25/26");
    }

    @Test
    void theChampionsListStartsAtLastSeasonsTopAndTheRelegationListAtTheNewcomers() {
        assertThat(footballApi.competitionTeams(LEAGUE, null, SeasonMarketType.COMPETITION_WINNER))
                .extracting(TeamCandidate::apiId)
                .containsExactly(ALPHA, BETA, GAMMA);
        List<TeamCandidate> relegation = footballApi.competitionTeams(LEAGUE, null, SeasonMarketType.WORST_RELEGATED);
        assertThat(relegation).extracting(TeamCandidate::apiId)
                .containsExactly(GAMMA, BETA, ALPHA);
        assertThat(relegation.getFirst().previousSeason()).as("promoted: Beniaminek").isNull();
        assertThat(relegation.get(1).previousSeason().place()).isEqualTo(3);
    }
}
