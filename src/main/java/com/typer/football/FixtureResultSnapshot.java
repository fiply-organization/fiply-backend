package com.typer.football;

import java.util.Set;

public record FixtureResultSnapshot(
        long fixtureApiId,
        FixtureStatus status,
        Integer goalsHome,
        Integer goalsAway,
        Set<Long> scorerApiIds,
        Set<Long> assistApiIds,
        int totalCards
) {
}
