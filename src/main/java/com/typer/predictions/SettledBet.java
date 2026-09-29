package com.typer.predictions;

import com.typer.shared.game.BetType;

import java.time.OffsetDateTime;
import java.util.UUID;

public record SettledBet(UUID id, BetType betType, int points, int maxPoints, OffsetDateTime settledAt) {
}
