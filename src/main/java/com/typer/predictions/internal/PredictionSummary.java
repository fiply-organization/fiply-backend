package com.typer.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Compact prediction summary shown on a match card.")
public record PredictionSummary(
        @Schema(description = "Fixture apiId") long fixtureId,
        @Schema(description = "Number of bets placed (1-4)") int betsPlaced,
        @Schema(description = "Total possible bets: exact score + 3 bonuses") int betsTotal,
        @Schema(description = "Predicted score, null when the score bet was not placed", example = "2:1") String exactScoreLabel,
        @Schema(description = "Whether the match has been settled") boolean resolved,
        @Schema(description = "Points earned, null until settled") Integer points
) {

    private static final int MATCH_BET_TOTAL = 4;

    static PredictionSummary of(long fixtureId, SavePredictionCommand command) {
        int betsPlaced = (command.hasExactScore() ? 1 : 0)
                + (command.scorerPlayerId() != null ? 1 : 0)
                + (command.assistPlayerId() != null ? 1 : 0)
                + (command.cardsBucket() != null ? 1 : 0);
        String label = command.hasExactScore() ? command.homeGoals() + ":" + command.awayGoals() : null;
        return new PredictionSummary(fixtureId, betsPlaced, MATCH_BET_TOTAL, label, false, null);
    }
}
