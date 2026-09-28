package com.typer.shared.game;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class CardsBucketTest {

    @ParameterizedTest
    @CsvSource({
            "0, NONE",
            "1, ONE_TO_FOUR",
            "4, ONE_TO_FOUR",
            "5, FIVE_OR_MORE",
            "11, FIVE_OR_MORE"
    })
    void cardsOfTheWholeMatchFallIntoTheBucketsTheAppShows(int totalCards, CardsBucket expected) {
        assertThat(CardsBucket.fromTotalCards(totalCards)).isEqualTo(expected);
    }
}
