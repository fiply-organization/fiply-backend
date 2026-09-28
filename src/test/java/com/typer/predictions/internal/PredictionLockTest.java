package com.typer.predictions.internal;

import com.typer.predictions.internal.port.FixturePort;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class PredictionLockTest {

    private static final Instant NOW = Instant.parse("2026-09-24T18:00:00Z");
    private static final OffsetDateTime LATER = OffsetDateTime.ofInstant(NOW.plusSeconds(3600), ZoneOffset.UTC);
    private static final OffsetDateTime EARLIER = OffsetDateTime.ofInstant(NOW.minusSeconds(3600), ZoneOffset.UTC);

    private final PredictionLock lock = new PredictionLock(Clock.fixed(NOW, ZoneOffset.UTC));

    private static FixturePort.FixtureView fixture(OffsetDateTime kickoff, boolean upcoming, boolean postponed) {
        return new FixturePort.FixtureView(555L, 1001L, 2026, kickoff, upcoming, postponed);
    }

    @Test
    void beforeTheWhistleNothingIsLockedAndNobodySeesAnything() {
        FixturePort.FixtureView upcoming = fixture(LATER, true, false);

        assertThat(lock.isLocked(upcoming)).isFalse();
        assertThat(lock.othersCanSee(upcoming)).isFalse();
    }

    @Test
    void fromTheWhistleBetsAreLockedAndVisibleToFellowMembers() {
        FixturePort.FixtureView kickedOff = fixture(EARLIER, false, false);

        assertThat(lock.isLocked(kickedOff)).isTrue();
        assertThat(lock.othersCanSee(kickedOff)).isTrue();
    }

    @Test
    void aPostponedMatchIsLockedButKeepsBetsHiddenBecauseItWillOpenAgain() {
        FixturePort.FixtureView postponed = fixture(LATER, false, true);

        assertThat(lock.isLocked(postponed)).isTrue();
        assertThat(lock.othersCanSee(postponed))
                .as("once a new date is set betting reopens, so anything seen now could be copied")
                .isFalse();
    }
}
