package com.typer.predictions;

import com.typer.shared.game.PredictionOutcome;

import java.util.UUID;

public record BetOutcome(UUID predictionId, PredictionOutcome outcome, int globalPoints) {
}
