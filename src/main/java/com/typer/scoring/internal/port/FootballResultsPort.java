package com.typer.scoring.internal.port;

import java.util.Optional;
import java.util.Set;

public interface FootballResultsPort {

    Optional<MatchResult> result(long fixtureApiId);

    boolean isPostponed(long fixtureApiId);

    record MatchResult(
            boolean finished,
            Integer goalsHome,
            Integer goalsAway,
            Set<Long> scorerApiIds,
            Set<Long> assistApiIds,
            int totalCards
    ) {

        public boolean hasScore() {
            return goalsHome != null && goalsAway != null;
        }
    }
}
