package com.typer.scoring.internal.adapter;

import com.typer.football.FixtureResultSnapshot;
import com.typer.football.FixtureStatus;
import com.typer.football.FootballApi;
import com.typer.scoring.internal.port.FootballResultsPort;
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

    @Override
    public boolean isPostponed(long fixtureApiId) {
        return footballApi.fixture(fixtureApiId)
                .map(fixture -> fixture.status() == FixtureStatus.POSTPONED)
                .orElse(false);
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
