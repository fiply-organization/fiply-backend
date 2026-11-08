package com.fiply.predictions.internal;

import com.fiply.football.FixtureDetailView;
import com.fiply.predictions.internal.port.LiveMatchPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class LiveFixtureService {

    private final LiveMatchPort liveMatchPort;
    private final PredictionDistributionService distributionService;

    public LiveFixture live(long fixtureApiId) {
        FixtureDetailView fixture = liveMatchPort.detail(fixtureApiId)
                .orElseThrow(() -> new FixtureNotFoundException(fixtureApiId));
        return new LiveFixture(
                fixture,
                liveMatchPort.events(fixtureApiId),
                liveMatchPort.statistics(fixtureApiId).orElseThrow(() -> new FixtureNotFoundException(fixtureApiId)),
                distributionService.distribution(fixtureApiId, null));
    }
}
