package com.typer.predictions.internal.web;

import com.typer.predictions.internal.SavePredictionCommand;
import com.typer.shared.game.CardsBucket;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.PositiveOrZero;

@Schema(description = "Match prediction to save. All four bets are independent: send the ones you want to "
        + "place or change; a field left out keeps the bet it had. Both score fields go together, and at least "
        + "one bet is required.")
record SavePredictionRequest(
        @Schema(description = "Predicted goals for the home team, together with awayGoals", example = "2")
        @PositiveOrZero @Max(value = MAX_GOALS, message = "goals must not exceed " + MAX_GOALS) Integer homeGoals,

        @Schema(description = "Predicted goals for the away team, together with homeGoals", example = "1")
        @PositiveOrZero @Max(value = MAX_GOALS, message = "goals must not exceed " + MAX_GOALS) Integer awayGoals,

        @Schema(description = "apiId of the predicted goalscorer; must be in either team's squad")
        Long scorerPlayerId,

        @Schema(description = "apiId of the predicted assist provider; must be in either team's squad")
        Long assistPlayerId,

        @Schema(description = "Predicted bucket for the cards of the whole match, both sides together: "
                + "NONE (0), ONE_TO_FOUR (1-4), FIVE_OR_MORE (5+)")
        CardsBucket cardsBucket
) {

    static final int MAX_GOALS = 99;

    @Schema(hidden = true)
    @AssertTrue(message = "homeGoals and awayGoals must be sent together")
    boolean isExactScoreComplete() {
        return (homeGoals == null) == (awayGoals == null);
    }

    @Schema(hidden = true)
    @AssertTrue(message = "at least one bet is required")
    boolean isAnyBetPresent() {
        return homeGoals != null || awayGoals != null
                || scorerPlayerId != null || assistPlayerId != null || cardsBucket != null;
    }

    SavePredictionCommand toCommand() {
        return new SavePredictionCommand(homeGoals, awayGoals, scorerPlayerId, assistPlayerId, cardsBucket);
    }
}
