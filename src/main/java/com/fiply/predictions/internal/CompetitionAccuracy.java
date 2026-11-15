package com.fiply.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

@Schema(description = "One row of the accuracy list: how the player does in a single competition.")
public record CompetitionAccuracy(
        @Schema(description = "Competition apiId") long competitionApiId,
        String name,
        @Nullable String logo,
        @Schema(description = "Points earned divided by the most the settled bets could have earned, 0..1, "
                + "counted the way the profile counts it", example = "0.85") double accuracy,
        @Schema(description = "Settled bets behind the percentage; cancelled matches are not counted",
                example = "20") long predictions,
        @Schema(description = "Settled bets of this competition that earned something (result WON), match bets "
                + "and season markets", example = "12") long wonPredictions,
        @Schema(description = "Points from this competition's match bets and season markets; the rows add up "
                + "to the points on the profile", example = "46") long points
) {
}
