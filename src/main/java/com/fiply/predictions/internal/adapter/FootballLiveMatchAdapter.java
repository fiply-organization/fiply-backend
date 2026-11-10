package com.fiply.predictions.internal.adapter;

import com.fiply.football.FixtureDetailView;
import com.fiply.football.FixtureEventInfo;
import com.fiply.football.FixtureStatistics;
import com.fiply.football.FootballApi;
import com.fiply.predictions.internal.port.LiveMatchPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
class FootballLiveMatchAdapter implements LiveMatchPort {

    private final FootballApi footballApi;

    @Override
    public Optional<FixtureDetailView> detail(long fixtureApiId) {
        return footballApi.fixture(fixtureApiId).map(FixtureDetailView::from);
    }

    @Override
    public List<FixtureEventInfo> events(long fixtureApiId) {
        return footballApi.fixtureEvents(fixtureApiId).orElseGet(List::of);
    }

    @Override
    public Optional<FixtureStatistics> statistics(long fixtureApiId) {
        return footballApi.fixtureStatistics(fixtureApiId);
    }
}
