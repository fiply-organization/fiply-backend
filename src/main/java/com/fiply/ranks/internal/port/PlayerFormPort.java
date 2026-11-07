package com.fiply.ranks.internal.port;

import com.fiply.shared.game.BetType;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public interface PlayerFormPort {

    List<SettledBet> settledMatchBets(UUID userId, Instant kickoffFrom, Instant kickoffTo);

    int longestPointsStreak(UUID userId, Instant kickoffFrom, Instant kickoffTo);

    boolean isVisibleTo(UUID viewerId, UUID playerId);

    boolean isActive(UUID playerId);

    record SettledBet(UUID id, BetType betType, int points, int maxPoints, boolean won, OffsetDateTime settledAt) {
    }
}
