package com.fiply.football;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class KnockoutRoundTest {

    @ParameterizedTest
    @CsvSource({
            "'Round of 32',ROUND_OF_32",
            "'Round of 16',ROUND_OF_16",
            "'Quarter-finals',QUARTER_FINALS",
            "'Semi-finals',SEMI_FINALS",
            "'Final',FINAL",
            "'3rd Place Final',THIRD_PLACE",
            "'Knockout Round Play-offs',PLAY_OFF",
            "'1st Round',OTHER"
    })
    void of_namesTheRoundsWeCanName(String round, KnockoutRound expected) {
        assertThat(KnockoutRound.of(round)).contains(expected);
    }

    @Test
    void of_semisAndQuartersAreNotTheFinal() {
        assertThat(KnockoutRound.of("Semi-finals"))
                .as("the word final is inside both of them, so order of matching is the whole test")
                .contains(KnockoutRound.SEMI_FINALS);
        assertThat(KnockoutRound.of("Quarter-finals")).contains(KnockoutRound.QUARTER_FINALS);
        assertThat(KnockoutRound.of("3rd Place Final")).contains(KnockoutRound.THIRD_PLACE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Regular Season - 12", "League Stage - 1", "Group A", "Group Stage - 3",
            "League A - 1", "League D - 6", "Play-offs A/B", "Play-offs C/D"})
    void of_aRoundPlayedInATableIsNotAKnockoutRoundAtAll(String round) {
        assertThat(KnockoutRound.of(round))
                .as("a bracket built out of league matchdays would be nonsense, so these are refused "
                        + "outright rather than filed under OTHER")
                .isEmpty();
    }

    @Test
    void of_missingRoundIsNotAKnockoutRound() {
        assertThat(KnockoutRound.of(null)).isEmpty();
        assertThat(KnockoutRound.of("  ")).isEmpty();
    }
}
