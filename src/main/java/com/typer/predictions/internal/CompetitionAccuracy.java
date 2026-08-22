package com.typer.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "One bar of the \"Skuteczność\" list: how the player does in a single competition.")
public record CompetitionAccuracy(
        @Schema(description = "Competition apiId") long competitionApiId,
        String name,
        String logo,
        @Schema(description = "Share of settled bets that came in, 0..1", example = "0.85") double accuracy,
        @Schema(description = "Settled bets behind the percentage; cancelled matches are not counted",
                example = "20") long predictions
) {
}
