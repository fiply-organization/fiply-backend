package com.fiply.predictions.internal;

import com.fiply.predictions.internal.domain.PredictionResult;
import com.fiply.shared.game.PredictionOutcome;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.util.List;

@Schema(description = "Settled prediction result: per-bet outcome and total points. Scoring is the same in "
        + "every group, so a group has no points of its own to report here.")
public record PredictionResultView(
        @Schema(description = "Fixture apiId") long fixtureId,
        @Schema(description = "Actual final score") ActualScore actualScore,
        List<BetResult> bets,
        @Schema(description = "Total points from the scoring rules") int totalGlobalPoints
) {

    @Schema(description = "Actual final score. Bets settle on the ninety-minute score, which is what home "
            + "and away carry; the shootout is here so a card can still say who went through.")
    public record ActualScore(
            @Nullable Integer home,
            @Nullable Integer away,
            @Schema(description = "Home shootout goals, null unless the match went to penalties. Never part "
                    + "of settling a bet") @Nullable Integer penaltyHome,
            @Schema(description = "Away shootout goals, null unless the match went to penalties. Never part "
                    + "of settling a bet") @Nullable Integer penaltyAway
    ) {
    }

    @Schema(description = "Outcome of a single bet.")
    public record BetResult(
            @Schema(description = "Bet type: EXACT_SCORE/SCORER/ASSIST/CARDS") String type,
            @Schema(description = "The user's pick, ready to display; NOBODY for a \"no scorer\" or \"no assist\" bet",
                    example = "3:1") String predicted,
            @Schema(description = "Picked player for SCORER/ASSIST bets, null for the other types and when nobody is true")
            @Nullable PlayerRef player,
            @Schema(description = "True on a SCORER bet on \"no scorer\" and an ASSIST bet on \"no assist\", which "
                    + "pick no player") boolean nobody,
            @Schema(description = "Granular outcome: EXACT_HIT/WINNER_HIT/HIT/MISS/VOID, null until settled")
            @Nullable PredictionOutcome outcome,
            @Schema(description = "WON / LOST / VOID (match cancelled) / PENDING") PredictionResult result,
            @Schema(description = "Points from the scoring rules, null until settled") @Nullable Integer points
    ) {
    }

    @Schema(name = "BetPlayerRef", description = "A picked player: apiId and name resolved at read time.")
    public record PlayerRef(long id, @Nullable String name) {
    }
}
