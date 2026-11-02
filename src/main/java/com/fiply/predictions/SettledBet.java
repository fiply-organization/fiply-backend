package com.fiply.predictions;

import com.fiply.shared.game.BetType;

import java.time.OffsetDateTime;
import java.util.UUID;

public record SettledBet(UUID id, BetType betType, int points, int maxPoints, boolean won, OffsetDateTime settledAt) {
}
