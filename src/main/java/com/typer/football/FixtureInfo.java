package com.typer.football;

import java.time.OffsetDateTime;

public record FixtureInfo(
        long apiId,
        long leagueApiId,
        OffsetDateTime kickoffAt,
        FixtureStatus status,
        Integer elapsed,
        TeamInfo home,
        TeamInfo away,
        Integer goalsHome,
        Integer goalsAway
) {
}
