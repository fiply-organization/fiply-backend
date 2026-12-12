package com.fiply.football.internal.domain;

import com.fiply.football.FixtureStatus;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class FixtureResultOverrideTest {

    private static Fixture finished(Integer goalsHome, Integer goalsAway, Integer fulltimeHome, Integer fulltimeAway) {
        Fixture fixture = Fixture.fromApi(1L, null, null, null, OffsetDateTime.parse("2026-12-01T20:00:00Z"), "R1");
        fixture.updateFromApi(fixture.getKickoffAt(), "R1", "FT", FixtureStatus.FINISHED, 90,
                goalsHome, goalsAway, fulltimeHome, fulltimeAway, null, null, null);
        return fixture;
    }

    @Test
    void anOverrideReplacesTheScoreAndOutlivesTheProvidersNextUpdate() {
        Fixture fixture = finished(1, 1, 1, 1);

        fixture.overrideResult(2, 1);
        fixture.updateFromApi(fixture.getKickoffAt(), "R1", "FT", FixtureStatus.FINISHED, 90, 1, 1, 1, 1,
                null, null, null);

        assertThat(fixture.getFulltimeHome()).isEqualTo(2);
        assertThat(fixture.getGoalsHome()).as("decided in ninety minutes, so the shown score follows").isEqualTo(2);
        assertThat(fixture.providerFulltimeHome()).isEqualTo(1);
    }

    @Test
    void clearingGoesBackToWhatTheProviderReportsLast() {
        Fixture fixture = finished(1, 1, 1, 1);
        fixture.overrideResult(2, 1);
        fixture.updateFromApi(fixture.getKickoffAt(), "R1", "FT", FixtureStatus.FINISHED, 90, 0, 1, 0, 1,
                null, null, null);

        fixture.clearResultOverride();

        assertThat(fixture.resultOverridden()).isFalse();
        assertThat(fixture.getFulltimeHome()).isZero();
        assertThat(fixture.getGoalsAway()).isEqualTo(1);
    }

    @Test
    void aMatchDecidedInExtraTimeKeepsItsFinalScoreAndOnlyTheNinetyMinutesChange() {
        Fixture fixture = finished(2, 1, 1, 1);

        fixture.overrideResult(0, 0);

        assertThat(fixture.getFulltimeHome()).isZero();
        assertThat(fixture.getGoalsHome()).isEqualTo(2);
    }
}
