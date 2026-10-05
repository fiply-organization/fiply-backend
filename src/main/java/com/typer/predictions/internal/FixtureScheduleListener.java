package com.typer.predictions.internal;

import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.FixturePort;
import com.typer.shared.events.FixturePostponedEvent;
import com.typer.shared.events.FixtureReopenedEvent;
import com.typer.shared.events.FixtureRescheduledEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
class FixtureScheduleListener {

    private final FixturePort fixturePort;
    private final UserPredictionRepository repository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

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
    void onFixturePostponed(FixturePostponedEvent event) {
        fixturePort.find(event.fixtureApiId())
                .filter(FixturePort.FixtureView::postponed)
                .ifPresent(fixture -> {
                    OffsetDateTime heldAt = OffsetDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
                    int held = repository.holdPendingOfFixture(fixture.apiId(), heldAt);
                    if (held == 0) {
                        return;
                    }
                    log.info("Held {} predictions of postponed fixture apiId={}", held, fixture.apiId());
                    Set<UUID> bettors = repository.findUsersHeldAt(fixture.apiId(), heldAt);
                    fixturePort.listFixtures(List.of(fixture.apiId())).stream().findFirst().ifPresent(item ->
                            eventPublisher.publishEvent(new FixturePostponementDetected(fixture.apiId(),
                                    teamName(item.home()), teamName(item.away()), bettors)));
                });
    }

    @ApplicationModuleListener
    void onFixtureReopened(FixtureReopenedEvent event) {
        fixturePort.find(event.fixtureApiId())
                .filter(FixturePort.FixtureView::upcoming)
                .ifPresent(fixture -> {
                    int cleared = repository.deleteHeldOfFixture(fixture.apiId());
                    if (cleared > 0) {
                        log.info("Cleared {} held predictions of fixture apiId={}, back on for {}",
                                cleared, fixture.apiId(), fixture.kickoffAt());
                    }
                });
    }

    private static String teamName(FixturePort.TeamRef team) {
        return team == null || team.name() == null ? "" : team.name();
    }
}
