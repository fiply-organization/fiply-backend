package com.typer.football.internal;

import com.typer.football.internal.domain.League;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CompetitionFormatTest {

    private static final Set<Long> LEAGUE_PHASE = Set.of(2L, 3L, 848L);

    @Test
    void theChampionsLeagueHasALeaguePhaseEvenThoughTheProviderCallsItACup() {
        League championsLeague = League.fromApi(2L, "UEFA Champions League", "Cup", "logo", "World", null, "flag");

        assertThat(CompetitionFormat.isKnockout(championsLeague, LEAGUE_PHASE))
                .as("the real provider types the Champions League as Cup, so the type alone would hide the "
                        + "league phase markets and put eight league matchdays into the bracket")
                .isFalse();
        assertThat(CompetitionFormat.hasLeaguePhase(championsLeague, LEAGUE_PHASE)).isTrue();
        assertThat(CompetitionFormat.isDecidedByFinal(championsLeague, LEAGUE_PHASE)).isTrue();
    }

    @Test
    void aTournamentTypedAsACupStaysAKnockout() {
        League worldCup = League.fromApi(1L, "World Cup", "Cup", "logo", "World", null, "flag");

        assertThat(CompetitionFormat.isKnockout(worldCup, LEAGUE_PHASE)).isTrue();
        assertThat(CompetitionFormat.hasLeaguePhase(worldCup, LEAGUE_PHASE)).isFalse();
        assertThat(CompetitionFormat.isDecidedByFinal(worldCup, LEAGUE_PHASE)).isTrue();
    }

    @Test
    void aDomesticLeagueIsNeitherAKnockoutNorDecidedByAFinal() {
        League premierLeague = League.fromApi(39L, "Premier League", "League", "logo", "England", "GB", "flag");

        assertThat(CompetitionFormat.isKnockout(premierLeague, LEAGUE_PHASE)).isFalse();
        assertThat(CompetitionFormat.isDecidedByFinal(premierLeague, LEAGUE_PHASE)).isFalse();
    }
}
