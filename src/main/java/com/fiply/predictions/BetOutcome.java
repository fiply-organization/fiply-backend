package com.fiply.predictions;

import com.fiply.shared.game.PredictionOutcome;

import java.util.UUID;

public record BetOutcome(UUID predictionId, PredictionOutcome outcome, int globalPoints, int maxPoints) {

    public static BetOutcome voided(UUID predictionId) {
        return new BetOutcome(predictionId, PredictionOutcome.VOID, 0, 0);
    }
}
