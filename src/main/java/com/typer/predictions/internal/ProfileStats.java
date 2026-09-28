package com.typer.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Lifetime numbers behind the statistics card on the profile.")
public record ProfileStats(
        @Schema(description = "Settled bets, the same ones the accuracy is counted from; a bet still waiting for its match and a bet on a cancelled match are not in it, so the per-competition rows add up to this", example = "156") long predictions,
        @Schema(description = "Points earned divided by the most the settled bets could have earned, 0..1: "
                + "a winner-only hit on the score counts as half of an exact one. Cancelled matches are left out "
                + "entirely, and the field is null until something is settled", example = "0.57")
        Double accuracy,
        @Schema(description = "Points from every settled bet", example = "2340") long points
) {
}
