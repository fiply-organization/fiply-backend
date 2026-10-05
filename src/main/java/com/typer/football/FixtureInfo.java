package com.typer.football;

import java.time.LocalDate;

import java.time.OffsetDateTime;

public record FixtureInfo(
        long apiId,
        long leagueApiId,
        int seasonYear,
        OffsetDateTime kickoffAt,
        LocalDate matchDay,
        FixtureStatus status,
        Integer elapsed,
        TeamInfo home,
        TeamInfo away,
        Integer goalsHome,
        Integer goalsAway,
        String round,
        Integer penaltyHome,
        Integer penaltyAway,
        boolean extraTime,
        Integer elapsedExtra,
        LivePeriod livePeriod
) {
}
