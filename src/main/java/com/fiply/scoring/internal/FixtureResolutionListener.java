package com.fiply.scoring.internal;

import com.fiply.shared.events.FixtureCancelledEvent;
import com.fiply.shared.events.FixtureFinishedEvent;
import com.fiply.shared.events.FixtureResultCorrectedEvent;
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
}
