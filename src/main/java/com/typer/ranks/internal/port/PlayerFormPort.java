package com.typer.ranks.internal.port;

import com.typer.shared.game.BetType;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public interface PlayerFormPort {

    List<SettledBet> settledMatchBets(UUID userId, Instant kickoffFrom, Instant kickoffTo);

    boolean isVisibleTo(UUID viewerId, UUID playerId);

    record SettledBet(UUID id, BetType betType, int points, int maxPoints, OffsetDateTime settledAt) {
    }
}
