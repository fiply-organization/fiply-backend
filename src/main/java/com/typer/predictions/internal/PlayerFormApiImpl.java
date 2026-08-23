package com.typer.predictions.internal;

import com.typer.predictions.PlayerFormApi;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
class PlayerFormApiImpl implements PlayerFormApi {

    private final UserPredictionRepository repository;

    @Override
    @Transactional(readOnly = true)
    public List<Integer> recentSettledPoints(UUID userId, int limit) {
        if (limit <= 0) {
            return List.of();
        }
        return repository.findRecentSettledPoints(userId, Limit.of(limit));
    }
}
