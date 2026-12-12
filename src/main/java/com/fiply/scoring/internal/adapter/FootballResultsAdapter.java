package com.fiply.scoring.internal.adapter;

import com.fiply.football.FixtureResultSnapshot;
import com.fiply.football.FixtureStatus;
import com.fiply.football.FootballApi;
import com.fiply.scoring.internal.port.FootballResultsPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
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
    public List<MatchCard> matches(Collection<Long> fixtureApiIds) {
        return footballApi.fixtures(fixtureApiIds).stream()
                .map(fixture -> new MatchCard(fixture.apiId(), fixture.leagueApiId(), fixture.home().name(),
                        fixture.away().name(), fixture.kickoffAt(), fixture.status()))
                .toList();
    }

    private MatchResult toMatchResult(FixtureResultSnapshot snapshot) {
        return new MatchResult(
                snapshot.status() == FixtureStatus.FINISHED,
                snapshot.goalsHome(),
                snapshot.goalsAway(),
                snapshot.scorerApiIds(),
                snapshot.assistApiIds(),
                snapshot.anyScorerGoal(),
                snapshot.anyAssistedGoal(),
                snapshot.totalCards()
        );
    }
}
