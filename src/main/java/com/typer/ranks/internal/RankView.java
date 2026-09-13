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
        @Schema(description = "Share of the bets in the window that came in, 0..1. Null while nothing in the "
                + "window is settled, because no bets is not the same as no hits. Counted per bet and over "
                + "the same window the rating is read from, so the three numbers on the card agree",
                example = "0.62")
        Double accuracy,
        @Schema(description = "When the tier last changed, null for a player who never had one")
        OffsetDateTime changedAt
) {

    @Schema(description = "Progress inside the current tier.")
    public record Progress(int current, int target) {
    }
}
