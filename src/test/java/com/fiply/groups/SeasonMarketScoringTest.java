package com.fiply.groups;

import com.fiply.shared.game.SeasonMarketType;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class SeasonMarketScoringTest {

    @ParameterizedTest(name = "{0}, decided by a final: {1} -> {2}")
    @CsvSource({
            "COMPETITION_WINNER, false, 30",
            "COMPETITION_WINNER, true, 20",
            "RUNNER_UP, true, 10",
            "WORST_RELEGATED, false, 15",
            "LEAGUE_PHASE_WINNER, true, 30",
            "LEAGUE_PHASE_LAST, true, 15",
            "TOP_SCORER, false, 20",
            "TOP_SCORER, true, 20",
            "TOP_ASSISTS, false, 10",
            "MOST_CLEAN_SHEETS_GK, false, 10",
            "MOST_CLEAN_SHEETS_DEF, true, 10"
    })
    void eachMarketPaysWhatTheTableSays(SeasonMarketType type, boolean decidedByFinal, int points) {
        assertThat(SeasonMarketScoring.pointsFor(type, decidedByFinal)).isEqualTo(points);
    }
}
