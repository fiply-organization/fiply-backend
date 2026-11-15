package com.fiply.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

@Schema(description = "Lifetime numbers behind the statistics card on the profile.")
public record ProfileStats(
        @Schema(description = "Settled bets, the same ones the accuracy is counted from; a bet still waiting for its match and a bet on a cancelled match are not in it, so the per-competition rows add up to this", example = "156") long predictions,
        @Schema(description = "Points earned divided by the most the settled bets could have earned, 0..1: "
                + "a winner-only hit on the score counts as half of an exact one. Cancelled matches are left out "
                + "entirely, and the field is null until something is settled", example = "0.57")
        @Nullable Double accuracy,
        @Schema(description = "Settled bets that earned something (result WON), a winner-only hit on the score "
                + "and a won season market included; the per-competition rows add up to this", example = "88")
        long wonPredictions,
        @Schema(description = "Points from every settled bet", example = "2340") long points,
        @Schema(description = "The longest run of settled matches in a row, by kickoff, in which the player's bets "
                + "on the match earned at least one point between them. A cancelled or postponed match neither "
                + "counts nor breaks the run; 0 until a settled match earned something", example = "7")
        int longestPointsStreak
) {
}
