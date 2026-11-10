package com.fiply.predictions.internal.domain;

import com.fiply.shared.game.PredictionOutcome;

import java.util.UUID;

public record ScoredPrediction(UUID id, UUID userId, PredictionOutcome outcome, int globalPoints, int maxPoints) {
}
