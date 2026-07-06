package com.typer.scoring.internal.port;

import java.util.Optional;
import java.util.Set;

public interface FootballResultsPort {

    Optional<MatchResult> result(long fixtureApiId);

    record MatchResult(
            boolean finished,
            int goalsHome,
            int goalsAway,
            Set<Long> scorerApiIds,
            Set<Long> assistApiIds,
            int totalCards
    ) {
    }
}
