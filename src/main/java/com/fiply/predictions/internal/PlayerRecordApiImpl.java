package com.fiply.predictions.internal;

import com.fiply.predictions.PlayerRecordApi;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
class PlayerRecordApiImpl implements PlayerRecordApi {

    private final UserPredictionRepository repository;

    @Override
    @Transactional(readOnly = true)
    public PlayerRecord recordOf(UUID userId) {
        return repository.recordOf(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public long matchesWithPoints(UUID userId, OffsetDateTime from, OffsetDateTime until) {
        return repository.countMatchesWithPoints(userId, from, until);
    }

    @Override
    @Transactional(readOnly = true)
    public long scorersHit(UUID userId, OffsetDateTime from, OffsetDateTime until) {
        return repository.countScorersHit(userId, from, until);
    }
}
