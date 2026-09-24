package com.typer.predictions.internal;

import com.typer.predictions.internal.port.FixturePort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.OffsetDateTime;

@Component
@RequiredArgsConstructor
class PredictionLock {

    private final Clock clock;

    boolean isLocked(FixturePort.FixtureView fixture) {
        return !fixture.upcoming() || !OffsetDateTime.now(clock).isBefore(fixture.kickoffAt());
    }

    boolean othersCanSee(FixturePort.FixtureView fixture) {
        return isLocked(fixture) && !fixture.postponed();
    }
}
