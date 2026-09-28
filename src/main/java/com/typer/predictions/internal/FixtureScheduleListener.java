package com.typer.predictions.internal;

import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.FixturePort;
import com.typer.shared.events.FixtureReopenedEvent;
import com.typer.shared.events.FixtureRescheduledEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
class FixtureScheduleListener {

    private final FixturePort fixturePort;
    private final UserPredictionRepository repository;

    @ApplicationModuleListener
    void onFixtureRescheduled(FixtureRescheduledEvent event) {
        fixturePort.find(event.fixtureApiId()).ifPresent(fixture -> {
            int moved = repository.moveKickoff(fixture.apiId(), fixture.kickoffAt());
            if (moved > 0) {
                log.info("Moved {} predictions of fixture apiId={} to kickoff {}",
                        moved, fixture.apiId(), fixture.kickoffAt());
            }
        });
    }

    @ApplicationModuleListener
    void onFixtureReopened(FixtureReopenedEvent event) {
        fixturePort.find(event.fixtureApiId())
                .filter(FixturePort.FixtureView::upcoming)
                .ifPresent(fixture -> {
                    int cleared = repository.deleteVoidedOfFixture(fixture.apiId());
                    if (cleared > 0) {
                        log.info("Cleared {} void predictions of fixture apiId={}, back on for {}",
                                cleared, fixture.apiId(), fixture.kickoffAt());
                    }
                });
    }
}
