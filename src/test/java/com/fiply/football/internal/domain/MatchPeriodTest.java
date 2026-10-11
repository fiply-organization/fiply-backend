package com.fiply.football.internal.domain;

import com.fiply.football.MatchPeriod;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class MatchPeriodTest {

    @ParameterizedTest(name = "{0}+{1}, {2} -> {3}")
    @CsvSource(nullValues = "null", value = {
            "12, null, null, FIRST_HALF",
            "45, 3, null, FIRST_HALF",
            "46, null, null, SECOND_HALF",
            "90, 5, null, SECOND_HALF",
            "91, null, null, EXTRA_TIME",
            "120, 1, null, EXTRA_TIME",
            "120, null, Penalty Shootout, PENALTIES"
    })
    void anEventBelongsToThePartOfTheMatchItsMinuteAndCommentSay(int minute, Integer extra, String comments,
                                                                 MatchPeriod expected) {
        FixtureEvent event = FixtureEvent.fromApi(null, minute, extra, 2001L, 4001L, "Player", null, null,
                "Goal", "Penalty", comments);

        assertThat(event.period()).isEqualTo(expected);
    }
}
