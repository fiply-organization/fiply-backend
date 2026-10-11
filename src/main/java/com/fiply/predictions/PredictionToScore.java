package com.fiply.predictions;

import com.fiply.shared.game.BetType;
import com.fiply.shared.game.CardsBucket;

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
