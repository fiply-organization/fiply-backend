package com.fiply.predictions.internal.port;

import com.fiply.football.FixtureDetailView;
import com.fiply.football.FixtureEventInfo;
import com.fiply.football.FixtureStatistics;

import java.util.List;
import java.util.Optional;

public interface LiveMatchPort {

    Optional<FixtureDetailView> detail(long fixtureApiId);

    List<FixtureEventInfo> events(long fixtureApiId);

    Optional<FixtureStatistics> statistics(long fixtureApiId);
}
