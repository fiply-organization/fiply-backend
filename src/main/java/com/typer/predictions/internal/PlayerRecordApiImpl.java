package com.typer.predictions.internal;

import com.typer.predictions.PlayerRecordApi;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
}
