package com.fiply.predictions.internal.web;

import com.fiply.predictions.internal.SavePredictionCommand;
import com.fiply.predictions.internal.SavePredictionCommand.PlayerPick;
import com.fiply.shared.game.CardsBucket;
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

        @Schema(description = "apiId of the predicted goalscorer; must be in either team's squad. Not together "
                + "with noScorer")
        Long scorerPlayerId,

        @Schema(description = "True bets that no goal counted for scorers is scored: extra time counts, the "
                + "shootout and own goals do not. Replaces a player pick, and a later scorerPlayerId replaces "
                + "it back. Not together with scorerPlayerId; false is the same as leaving it out")
        Boolean noScorer,

        @Schema(description = "apiId of the predicted assist provider; must be in either team's squad. Not "
                + "together with noAssist")
        Long assistPlayerId,

        @Schema(description = "True bets that no goal counted for scorers has an assist. Replaces a player pick, "
                + "and a later assistPlayerId replaces it back. Not together with assistPlayerId; false is the "
                + "same as leaving it out")
        Boolean noAssist,

        @Schema(description = "Predicted bucket for the cards of the whole match, both sides together: "
                + "ZERO_TO_ONE (0-1), TWO_TO_FOUR (2-4), FIVE_OR_MORE (5+). NONE (0) and ONE_TO_FOUR (1-4) "
                + "are the old buckets, still accepted for a while for older app versions")
        CardsBucket cardsBucket
) {

    static final int MAX_GOALS = 99;

    @Schema(hidden = true)
    @AssertTrue(message = "homeGoals and awayGoals must be sent together")
    boolean isExactScoreComplete() {
        return (homeGoals == null) == (awayGoals == null);
    }

    @Schema(hidden = true)
    @AssertTrue(message = "scorerPlayerId and noScorer must not be sent together")
    boolean isScorerUnambiguous() {
        return scorerPlayerId == null || !Boolean.TRUE.equals(noScorer);
    }

    @Schema(hidden = true)
    @AssertTrue(message = "assistPlayerId and noAssist must not be sent together")
    boolean isAssistUnambiguous() {
        return assistPlayerId == null || !Boolean.TRUE.equals(noAssist);
    }

    @Schema(hidden = true)
    @AssertTrue(message = "at least one bet is required")
    boolean isAnyBetPresent() {
        return homeGoals != null || awayGoals != null
                || scorerPlayerId != null || Boolean.TRUE.equals(noScorer)
                || assistPlayerId != null || Boolean.TRUE.equals(noAssist)
                || cardsBucket != null;
    }

    SavePredictionCommand toCommand() {
        return new SavePredictionCommand(homeGoals, awayGoals,
                PlayerPick.of(scorerPlayerId, Boolean.TRUE.equals(noScorer)),
                PlayerPick.of(assistPlayerId, Boolean.TRUE.equals(noAssist)),
                cardsBucket);
    }
}
