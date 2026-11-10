package com.fiply.football.internal.domain;

import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class FixturePredictionTest {

    @Test
    void aRowRecordingOnlyThatTheProviderHadNothingIsNotAForecast() {
        FixturePrediction prediction = FixturePrediction.fromApi(null, OffsetDateTime.parse("2026-11-10T12:00:00Z"));

        assertThat(prediction.hasForecast()).isFalse();

        prediction.updateOutcome(null, null, 45, 30, 25);

        assertThat(prediction.hasForecast()).isTrue();
    }
}
