package com.fiply.football;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class LivePeriodTest {

    @ParameterizedTest
    @CsvSource({
            "1H, 23, FIRST_HALF",
            "HT, 45, HALF_TIME",
            "2H, 67, SECOND_HALF",
            "ET, 98, EXTRA_TIME",
            "P, 120, PENALTIES",
            "INT, 30, INTERRUPTED",
            "SUSP, 30, INTERRUPTED"
    })
    void fromProviderStatus_mapsEveryPlayingStatus(String status, int elapsed, LivePeriod expected) {
        assertThat(LivePeriod.fromProviderStatus(status, elapsed)).contains(expected);
    }

    @ParameterizedTest
    @CsvSource({
            "90, BREAK_BEFORE_EXTRA_TIME",
            "105, EXTRA_TIME_BREAK",
            "120, BREAK_BEFORE_PENALTIES"
    })
    void fromProviderStatus_tellsTheExtraTimePausesApartByTheStoppedClock(int elapsed, LivePeriod expected) {
        assertThat(LivePeriod.fromProviderStatus("BT", elapsed)).contains(expected);
    }

    @Test
    void fromProviderStatus_extraTimePauseWithoutAClock_isTheOneBeforeExtraTime() {
        assertThat(LivePeriod.fromProviderStatus("BT", null)).contains(LivePeriod.BREAK_BEFORE_EXTRA_TIME);
    }

    @Test
    void fromProviderStatus_notInPlay_isEmpty() {
        assertThat(LivePeriod.fromProviderStatus("FT", 90)).isEmpty();
        assertThat(LivePeriod.fromProviderStatus(null, null)).isEmpty();
    }
}
