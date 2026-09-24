package com.typer.football;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class FixtureStatusTest {

    @ParameterizedTest
    @CsvSource({
            "NS, UPCOMING",
            "TBD, UPCOMING",
            "1H, LIVE",
            "HT, LIVE",
            "2H, LIVE",
            "ET, LIVE",
            "P, LIVE",
            "SUSP, LIVE",
            "FT, FINISHED",
            "AET, FINISHED",
            "PEN, FINISHED",
            "AWD, FINISHED",
            "WO, FINISHED",
            "PST, POSTPONED",
            "CANC, CANCELLED",
            "ABD, ABANDONED"
    })
    void fromShort_mapsApiCodesToNormalizedStatus(String shortCode, FixtureStatus expected) {
        assertThat(FixtureStatus.fromShort(shortCode)).isEqualTo(expected);
    }

    @Test
    void fromShort_fallsBackToUpcomingForUnknownCode(){
        assertThat(FixtureStatus.fromShort("XYZ")).isEqualTo(FixtureStatus.UPCOMING);
    }

    @Test
    void anAbandonedMatchIsNotSettledBecauseItIsOftenFinishedLater() {
        assertThat(FixtureStatus.ABANDONED.isSettled()).isFalse();
        assertThat(FixtureStatus.ABANDONED.isLive()).isFalse();
    }

    @Test
    void statusHelpers_reflectLifecycle() {
        assertThat(FixtureStatus.FINISHED.isFinished()).isTrue();
        assertThat(FixtureStatus.LIVE.isLive()).isTrue();
        assertThat(FixtureStatus.UPCOMING.isFinished()).isFalse();
        assertThat(FixtureStatus.UPCOMING.isLive()).isFalse();
    }
}
