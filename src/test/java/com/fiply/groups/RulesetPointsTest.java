package com.fiply.groups;

import com.fiply.shared.game.BetType;
import com.fiply.shared.game.PredictionOutcome;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class RulesetPointsTest {

    private final RulesetPoints ruleset = new RulesetPoints(3, 1, 1, 1, 1, null);

    @ParameterizedTest
    @CsvSource({
            "EXACT_SCORE, EXACT_HIT, 3",
            "EXACT_SCORE, WINNER_HIT, 1",
            "EXACT_SCORE, MISS, 0",
            "EXACT_SCORE, VOID, 0",
            "SCORER, HIT, 1",
            "SCORER, MISS, 0",
            "SCORER, VOID, 0",
            "ASSIST, HIT, 1",
            "ASSIST, MISS, 0",
            "CARDS, HIT, 1",
            "CARDS, MISS, 0",
            "CARDS, VOID, 0"
    })
    void pointsFor_mapsOutcomeToRulesetPoints(BetType type, PredictionOutcome outcome, int expected) {
        assertThat(ruleset.pointsFor(type, outcome)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
            "EXACT_SCORE, 4",
            "SCORER, 2",
            "ASSIST, 2",
            "CARDS, 1"
    })
    void theMostABetCanBringIsItsBestOutcome(BetType type, int expected) {
        RulesetPoints standard = new RulesetPoints(4, 2, 2, 2, 1, null);

        assertThat(standard.maxFor(type)).isEqualTo(expected);
    }
}
