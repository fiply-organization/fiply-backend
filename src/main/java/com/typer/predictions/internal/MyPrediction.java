package com.typer.predictions.internal;

import com.typer.predictions.internal.domain.UserPrediction;
import com.typer.predictions.internal.port.GroupContextPort;
import com.typer.shared.game.BetType;
import com.typer.shared.game.CardsBucket;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.Map;

@Schema(description = "The user's current bets for a fixture plus lock state and group context.")
public record MyPrediction(
        @Schema(description = "Fixture apiId") long fixtureId,
        @Schema(description = "True once predictions can no longer be changed (kickoff passed or not upcoming)") boolean locked,
        @Schema(description = "Predicted exact score, null if not placed") ExactScoreView exactScore,
        @Schema(description = "Predicted goalscorer apiId, null if not placed") Long scorerPlayerId,
        @Schema(description = "Predicted assist apiId, null if not placed") Long assistPlayerId,
        @Schema(description = "Predicted cards bucket, null if not placed") CardsBucket cardsBucket,
        @Schema(description = "Groups this prediction counts in") List<GroupContextPort.GroupRef> groups
) {

    @Schema(description = "Predicted exact score.")
    public record ExactScoreView(Integer home, Integer away) {
    }

    static MyPrediction from(long fixtureId,
                             boolean locked,
                             Map<BetType, UserPrediction> byType,
                             List<GroupContextPort.GroupRef> groups) {
        UserPrediction exact = byType.get(BetType.EXACT_SCORE);
        ExactScoreView exactScore = exact == null
                ? null
                : new ExactScoreView(exact.getPredictedHomeGoals(), exact.getPredictedAwayGoals());
        return new MyPrediction(
                fixtureId,
                locked,
                exactScore,
                playerId(byType.get(BetType.SCORER)),
                playerId(byType.get(BetType.ASSIST)),
                cardsBucket(byType.get(BetType.CARDS)),
                groups
        );
    }

    private static Long playerId(UserPrediction prediction) {
        return prediction == null ? null : prediction.getPredictedPlayerApiId();
    }

    private static CardsBucket cardsBucket(UserPrediction prediction) {
        return prediction == null ? null : prediction.getPredictedCardsBucket();
    }
}
