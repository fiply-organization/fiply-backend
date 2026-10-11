package com.fiply.predictions.internal.adapter;

import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.shared.PlayerActivity;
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
