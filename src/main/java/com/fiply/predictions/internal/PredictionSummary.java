package com.fiply.predictions.internal;

import com.fiply.predictions.internal.domain.UserPrediction;
import com.fiply.shared.game.BetType;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.util.Map;

@Schema(description = "Compact prediction summary shown on a match card.")
public record PredictionSummary(
        @Schema(description = "Fixture apiId") long fixtureId,
        @Schema(description = "Number of bets placed (1-4)") int betsPlaced,
        @Schema(description = "Total possible bets: exact score + 3 bonuses") int betsTotal,
        @Schema(description = "Predicted score, null when the score bet was not placed", example = "2:1") @Nullable String exactScoreLabel,
        @Schema(description = "Whether the match has been settled") boolean resolved,
        @Schema(description = "Points earned, null until settled") @Nullable Integer points
) {

    static PredictionSummary of(long fixtureId, Map<BetType, UserPrediction> placed) {
        UserPrediction exact = placed.get(BetType.EXACT_SCORE);
        String label = exact == null ? null : exact.getPredictedHomeGoals() + ":" + exact.getPredictedAwayGoals();
        return new PredictionSummary(fixtureId, placed.size(), MatchBets.TOTAL, label, false, null);
    }
}
