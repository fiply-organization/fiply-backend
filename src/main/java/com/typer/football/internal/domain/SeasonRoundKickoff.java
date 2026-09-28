package com.typer.football.internal.domain;

import com.typer.football.FixtureStatus;

import java.time.OffsetDateTime;

public record SeasonRoundKickoff(Long seasonId, String round, OffsetDateTime kickoffAt, FixtureStatus status) {
}
