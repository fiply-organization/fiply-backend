package com.typer.predictions.internal;

import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.FixturePort;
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
}
