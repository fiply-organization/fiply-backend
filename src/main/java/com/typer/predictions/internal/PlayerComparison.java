package com.typer.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

@Schema(description = "Two players' lifetime numbers side by side. Only somebody you share a group with "
        + "can be compared, which is the same rule that governs seeing their bets on a match.")
public record PlayerComparison(
        @Schema(description = "The player asking") Side me,
        @Schema(description = "The player being compared against") Side them
) {

    @Schema(name = "PlayerComparisonSide", description = "One player's side of the comparison.")
    public record Side(
            UUID userId,
            @Schema(description = "Public nickname") String login,
            @Schema(description = "Avatar, null when the player has none") String avatar,
            @Schema(description = "Settled bets, counted the way the profile counts them") long predictions,
            @Schema(description = "Share of settled bets that came in, 0..1. Cancelled matches are left out "
                    + "and the field is null until something is settled")
            Double accuracy,
            @Schema(description = "Points from every settled bet") long points
    ) {
    }
}
