package com.fiply.predictions.internal;

import com.fiply.shared.game.CardsBucket;

public record SavePredictionCommand(
        Integer homeGoals,
        Integer awayGoals,
        Long scorerPlayerId,
        Long assistPlayerId,
        CardsBucket cardsBucket
) {

    boolean hasExactScore() {
        return homeGoals != null && awayGoals != null;
    }
}
