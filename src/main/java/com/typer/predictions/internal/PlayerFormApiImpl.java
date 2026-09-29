package com.typer.predictions.internal;

import com.typer.predictions.PlayerFormApi;
import com.typer.predictions.SettledBet;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.GroupContextPort;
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
    private final GroupContextPort groupContextPort;

    @Override
    @Transactional(readOnly = true)
    public List<SettledBet> settledMatchBets(UUID userId, Instant kickoffFrom, Instant kickoffTo) {
        return repository.findSettledMatchBets(userId, kickoffFrom.atOffset(ZoneOffset.UTC),
                        kickoffTo.atOffset(ZoneOffset.UTC)).stream()
                .map(row -> new SettledBet(row.id(), row.betType(), row.points(), row.maxPoints(), row.settledAt()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isVisibleTo(UUID viewerId, UUID playerId) {
        return viewerId.equals(playerId) || groupContextPort.groupPeers(viewerId).contains(playerId);
    }
}
