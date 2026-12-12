package com.fiply.scoring.internal.port;

import com.fiply.football.FixtureStatus;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface FootballResultsPort {

    Optional<MatchResult> result(long fixtureApiId);

    List<MatchCard> matches(Collection<Long> fixtureApiIds);

    record MatchCard(long fixtureApiId, long leagueApiId, String home, String away, OffsetDateTime kickoffAt,
                     FixtureStatus status) {
    }

    record MatchResult(
            boolean finished,
            Integer goalsHome,
            Integer goalsAway,
            Set<Long> scorerApiIds,
            Set<Long> assistApiIds,
            boolean anyScorerGoal,
            boolean anyAssistedGoal,
            int totalCards
    ) {

        public boolean hasScore() {
            return goalsHome != null && goalsAway != null;
        }
    }
}
