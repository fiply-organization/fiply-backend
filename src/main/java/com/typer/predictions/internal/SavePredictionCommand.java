package com.typer.predictions.internal;

import com.typer.shared.game.CardsBucket;

public record SavePredictionCommand(
        int homeGoals,
        int awayGoals,
        Long scorerPlayerId,
        Long assistPlayerId,
        CardsBucket cardsBucket
) {
}
