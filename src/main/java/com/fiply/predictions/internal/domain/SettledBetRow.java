package com.fiply.predictions.internal.domain;

import com.fiply.shared.game.BetType;

import java.time.OffsetDateTime;
import java.util.UUID;

public record SettledBetRow(UUID id, BetType betType, int points, int maxPoints, boolean won, OffsetDateTime settledAt) {
}
