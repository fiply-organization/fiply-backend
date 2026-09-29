package com.typer.predictions.internal.domain;

import com.typer.shared.game.BetType;

import java.time.OffsetDateTime;
import java.util.UUID;

public record SettledBetRow(UUID id, BetType betType, int points, int maxPoints, OffsetDateTime settledAt) {
}
