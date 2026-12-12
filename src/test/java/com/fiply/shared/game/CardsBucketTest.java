package com.fiply.shared.game;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class CardsBucketTest {

    @ParameterizedTest
    @CsvSource({
            "0, ZERO_TO_ONE",
            "1, ZERO_TO_ONE",
            "2, TWO_TO_FOUR",
            "4, TWO_TO_FOUR",
            "5, FIVE_OR_MORE",
            "11, FIVE_OR_MORE"
    })
    void cardsOfTheWholeMatchFallIntoExactlyOneCurrentBucket(int totalCards, CardsBucket expected) {
        assertThat(CardsBucket.covering(totalCards).stream().filter(bucket -> !bucket.isLegacy()))
                .containsExactly(expected);
    }

    @ParameterizedTest
    @CsvSource({
            "0, NONE",
            "1, ONE_TO_FOUR",
            "4, ONE_TO_FOUR",
            "5, FIVE_OR_MORE"
    })
    void legacyBetsStillSettleOnTheOldBuckets(int totalCards, CardsBucket expected) {
        assertThat(CardsBucket.covering(totalCards).stream()
                .filter(bucket -> bucket.isLegacy() || bucket == CardsBucket.FIVE_OR_MORE))
                .containsExactly(expected);
    }

    @Test
    void oneCardIsBothTheOldAndTheNewBucket() {
        assertThat(CardsBucket.covering(1)).containsExactlyInAnyOrder(CardsBucket.ZERO_TO_ONE, CardsBucket.ONE_TO_FOUR);
    }
}
