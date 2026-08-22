package com.typer.predictions;

import com.typer.shared.game.BetType;
import com.typer.shared.game.CardsBucket;

import java.util.UUID;

public record PredictionToScore(
        UUID predictionId,
        UUID userId,
        BetType type,
        Integer homeGoals,
        Integer awayGoals,
        Long playerApiId,
        CardsBucket cardsBucket
) {
}
