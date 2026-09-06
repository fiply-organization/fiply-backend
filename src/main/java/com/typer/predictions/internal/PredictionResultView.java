package com.typer.predictions.internal;

import com.typer.predictions.internal.domain.PredictionResult;
import com.typer.shared.game.PredictionOutcome;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

@Schema(description = "Settled prediction result: per-bet outcome, total points and points per group.")
public record PredictionResultView(
        @Schema(description = "Fixture apiId") long fixtureId,
        @Schema(description = "Actual final score") ActualScore actualScore,
        List<BetResult> bets,
        @Schema(description = "Total points from the default ruleset") int totalGlobalPoints,
        @Schema(description = "Points recomputed per group (rulesets may differ)") List<GroupPoints> pointsPerGroup
) {

    @Schema(description = "Actual final score. Bets settle on the ninety-minute score, which is what home "
            + "and away carry; the shootout is here so a card can still say who went through.")
    public record ActualScore(
            Integer home,
            Integer away,
            @Schema(description = "Home shootout goals, null unless the match went to penalties. Never part "
                    + "of settling a bet") Integer penaltyHome,
            @Schema(description = "Away shootout goals, null unless the match went to penalties. Never part "
                    + "of settling a bet") Integer penaltyAway
    ) {
    }

    @Schema(description = "Outcome of a single bet.")
    public record BetResult(
            @Schema(description = "Bet type: EXACT_SCORE/SCORER/ASSIST/CARDS") String type,
            @Schema(description = "The user's pick, ready to display", example = "3:1") String predicted,
            @Schema(description = "Picked player for SCORER/ASSIST bets, null for the other types") PlayerRef player,
            @Schema(description = "Granular outcome: EXACT_HIT/WINNER_HIT/HIT/MISS/VOID") PredictionOutcome outcome,
            @Schema(description = "WON / LOST / VOID (match cancelled) / PENDING") PredictionResult result,
            @Schema(description = "Points from the default ruleset") int points
    ) {
    }

    @Schema(name = "BetPlayerRef", description = "A picked player: apiId and name resolved at read time.")
    public record PlayerRef(long id, String name) {
    }

    @Schema(description = "Points earned within one group.")
    public record GroupPoints(UUID groupId, String name, int points) {
    }
}
