package com.typer.predictions.internal;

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

    @Schema(description = "Actual final score.")
    public record ActualScore(Integer home, Integer away) {
    }

    @Schema(description = "Outcome of a single bet.")
    public record BetResult(
            @Schema(description = "Bet type: EXACT_SCORE/SCORER/ASSIST/CARDS") String type,
            @Schema(description = "The user's pick") String predicted,
            @Schema(description = "Whether the bet was won") boolean hit,
            @Schema(description = "Points from the default ruleset") int points
    ) {
    }

    @Schema(description = "Points earned within one group.")
    public record GroupPoints(UUID groupId, String name, int points) {
    }
}
