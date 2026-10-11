package com.fiply.football.internal.domain;

import com.fiply.football.FixtureStatus;

import java.time.OffsetDateTime;

public record SeasonRoundKickoff(Long seasonId, String round, OffsetDateTime kickoffAt, FixtureStatus status) {
}
