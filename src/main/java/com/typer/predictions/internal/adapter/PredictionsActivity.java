package com.typer.predictions.internal.adapter;

import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.shared.PlayerActivity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
class PredictionsActivity implements PlayerActivity {

    private final UserPredictionRepository repository;

    @Override
    public boolean hasActivity(UUID userId) {
        return repository.existsByUserId(userId);
    }
}
