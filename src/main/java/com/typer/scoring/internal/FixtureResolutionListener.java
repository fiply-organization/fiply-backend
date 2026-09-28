package com.typer.scoring.internal;

import com.typer.shared.events.FixtureCancelledEvent;
import com.typer.shared.events.FixtureFinishedEvent;
import com.typer.shared.events.FixturePostponedEvent;
import com.typer.shared.events.FixtureResultCorrectedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class FixtureResolutionListener {

    private final ScoringService scoringService;

    @ApplicationModuleListener
    void onFixtureFinished(FixtureFinishedEvent event) {
        scoringService.rescore(event.fixtureApiId());
    }

    @ApplicationModuleListener
    void onFixtureResultCorrected(FixtureResultCorrectedEvent event) {
        scoringService.rescore(event.fixtureApiId());
    }

    @ApplicationModuleListener
    void onFixtureCancelled(FixtureCancelledEvent event) {
        scoringService.voidFixture(event.fixtureApiId());
    }

    @ApplicationModuleListener
    void onFixturePostponed(FixturePostponedEvent event) {
        scoringService.voidPostponed(event.fixtureApiId());
    }
}
