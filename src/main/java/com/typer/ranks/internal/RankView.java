package com.typer.ranks.internal;

import com.typer.ranks.RankTier;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "The player's standing on the rank ladder, computed from their recent form rather "
        + "than their lifetime total, so it moves in both directions.")
public record RankView(
        RankTier tier,
        @Schema(description = "Points from the window of recent settled bets that the tier is read from")
        int rating,
        @Schema(description = "How far into the tier the player is. While unranked it counts settled bets "
                + "towards the minimum instead")
        Progress progress,
        @Schema(description = "Settled bets currently inside the window") int settledPredictions,
        @Schema(description = "When the tier last changed, null for a player who never had one")
        OffsetDateTime changedAt
) {

    @Schema(description = "Progress inside the current tier.")
    public record Progress(int current, int target) {
    }
}
