package com.typer.predictions.internal.web;

import com.typer.predictions.internal.SavePredictionCommand;
import com.typer.shared.game.CardsBucket;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

@Schema(description = "Match prediction to save. Exact score is required; the three bonus bets are optional (omit a field to remove that bonus).")
record SavePredictionRequest(
        @Schema(description = "Predicted goals for the home team", example = "2")
        @NotNull @PositiveOrZero Integer homeGoals,

        @Schema(description = "Predicted goals for the away team", example = "1")
        @NotNull @PositiveOrZero Integer awayGoals,

        @Schema(description = "apiId of the predicted goalscorer; must be in either team's squad")
        Long scorerPlayerId,

        @Schema(description = "apiId of the predicted assist provider; must be in either team's squad")
        Long assistPlayerId,

        @Schema(description = "Predicted total-cards bucket: NONE (0), UNDER_3 (1-2), OVER_3 (3+)")
        CardsBucket cardsBucket
) {

    SavePredictionCommand toCommand() {
        return new SavePredictionCommand(homeGoals, awayGoals, scorerPlayerId, assistPlayerId, cardsBucket);
    }
}
