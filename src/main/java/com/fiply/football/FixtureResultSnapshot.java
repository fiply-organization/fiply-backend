package com.fiply.football;

import java.util.Set;

public record FixtureResultSnapshot(
        long fixtureApiId,
        FixtureStatus status,
        Integer goalsHome,
        Integer goalsAway,
        Set<Long> scorerApiIds,
        Set<Long> assistApiIds,
        boolean anyScorerGoal,
        boolean anyAssistedGoal,
        int totalCards
) {
}
