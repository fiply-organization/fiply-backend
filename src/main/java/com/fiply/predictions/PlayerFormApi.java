package com.fiply.predictions;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface PlayerFormApi {

    List<SettledBet> settledMatchBets(UUID userId, Instant kickoffFrom, Instant kickoffTo);

    int longestPointsStreak(UUID userId, Instant kickoffFrom, Instant kickoffTo);

    boolean isVisibleTo(UUID viewerId, UUID playerId);

    boolean isActive(UUID playerId);
}
