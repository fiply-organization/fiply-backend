package com.fiply.ranks.internal.adapter;

import com.fiply.predictions.PlayerFormApi;
import com.fiply.ranks.internal.port.PlayerFormPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class PredictionsFormAdapter implements PlayerFormPort {

    private final PlayerFormApi playerFormApi;

    @Override
    public List<SettledBet> settledMatchBets(UUID userId, Instant kickoffFrom, Instant kickoffTo) {
        return playerFormApi.settledMatchBets(userId, kickoffFrom, kickoffTo).stream()
                .map(bet -> new SettledBet(bet.id(), bet.betType(), bet.points(), bet.maxPoints(), bet.won(), bet.settledAt()))
                .toList();
    }

    @Override
    public int longestPointsStreak(UUID userId, Instant kickoffFrom, Instant kickoffTo) {
        return playerFormApi.longestPointsStreak(userId, kickoffFrom, kickoffTo);
    }

    @Override
    public boolean isVisibleTo(UUID viewerId, UUID playerId) {
        return playerFormApi.isVisibleTo(viewerId, playerId);
    }

    @Override
    public boolean isActive(UUID playerId) {
        return playerFormApi.isActive(playerId);
    }
}
