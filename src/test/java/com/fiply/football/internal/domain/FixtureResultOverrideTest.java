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

    private static Fixture finishedFinal(int home, int away, Integer penaltyHome, Integer penaltyAway,
                                         int fulltimeHome, int fulltimeAway, FixtureSide winner) {
        Fixture fixture = Fixture.fromApi(1L, null, Team.fromApi(11L, "Home", "HOM", null, null),
                Team.fromApi(22L, "Away", "AWA", null, null), OffsetDateTime.parse("2026-12-01T20:00:00Z"), "Final");
        fixture.updateFromApi(fixture.getKickoffAt(), "Final", "FT", FixtureStatus.FINISHED, 90,
                home, away, fulltimeHome, fulltimeAway, penaltyHome, penaltyAway, winner);
        return fixture;
    }

    @Test
    void anOverriddenResultDecidedInNinetyMinutesAlsoDecidesTheWinner() {
        Fixture fixture = finishedFinal(2, 1, null, null, 2, 1, FixtureSide.HOME);

        fixture.overrideResult(1, 2);

        assertThat(fixture.winnerTeamApiId())
                .as("the final and the season market must not crown the side the corrected score has losing")
                .isEqualTo(22L);
        assertThat(fixture.loserTeamApiId()).isEqualTo(11L);

        fixture.clearResultOverride();

        assertThat(fixture.winnerTeamApiId()).isEqualTo(11L);
    }

    @Test
    void aWinnerDecidedAfterTheNinetyMinutesStaysTheProviders() {
        Fixture fixture = finishedFinal(1, 1, 4, 3, 1, 1, FixtureSide.HOME);

        fixture.overrideResult(0, 0);

        assertThat(fixture.winnerTeamApiId()).isEqualTo(11L);
    }

    @Test
    void aMatchDecidedInExtraTimeKeepsItsFinalScoreAndOnlyTheNinetyMinutesChange() {
        Fixture fixture = finished(2, 1, 1, 1);

        fixture.overrideResult(0, 0);

        assertThat(fixture.getFulltimeHome()).isZero();
        assertThat(fixture.getGoalsHome()).isEqualTo(2);
    }
}
