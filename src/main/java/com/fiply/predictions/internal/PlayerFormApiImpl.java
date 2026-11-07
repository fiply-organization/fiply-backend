package com.fiply.predictions.internal;

import com.fiply.predictions.PlayerFormApi;
import com.fiply.predictions.SettledBet;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.predictions.internal.port.UserDirectoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
class PlayerFormApiImpl implements PlayerFormApi {

    private final UserPredictionRepository repository;
    private final UserDirectoryPort userDirectoryPort;

    @Override
    @Transactional(readOnly = true)
    public List<SettledBet> settledMatchBets(UUID userId, Instant kickoffFrom, Instant kickoffTo) {
        return repository.findSettledMatchBets(userId, kickoffFrom.atOffset(ZoneOffset.UTC),
                        kickoffTo.atOffset(ZoneOffset.UTC)).stream()
                .map(row -> new SettledBet(row.id(), row.betType(), row.points(), row.maxPoints(), row.won(), row.settledAt()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public int longestPointsStreak(UUID userId, Instant kickoffFrom, Instant kickoffTo) {
        return repository.longestPointsStreakBetween(userId, kickoffFrom.atOffset(ZoneOffset.UTC),
                kickoffTo.atOffset(ZoneOffset.UTC));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isVisibleTo(UUID viewerId, UUID playerId) {
        return viewerId.equals(playerId) || userDirectoryPort.isActive(playerId);
    }

    @Override
    public boolean isActive(UUID playerId) {
        return userDirectoryPort.isActive(playerId);
    }
}
