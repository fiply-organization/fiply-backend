package com.fiply.scoring.internal.adapter;

import com.fiply.football.FixtureResultSnapshot;
import com.fiply.football.FixtureStatus;
import com.fiply.football.FootballApi;
import com.fiply.scoring.internal.port.FootballResultsPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
class FootballResultsAdapter implements FootballResultsPort {

    private final FootballApi footballApi;

    @Override
    public Optional<MatchResult> result(long fixtureApiId) {
        return footballApi.resultSnapshot(fixtureApiId).map(this::toMatchResult);
    }

    private MatchResult toMatchResult(FixtureResultSnapshot snapshot) {
        return new MatchResult(
                snapshot.status() == FixtureStatus.FINISHED,
                snapshot.goalsHome(),
                snapshot.goalsAway(),
                snapshot.scorerApiIds(),
                snapshot.assistApiIds(),
                snapshot.totalCards()
        );
    }
}
