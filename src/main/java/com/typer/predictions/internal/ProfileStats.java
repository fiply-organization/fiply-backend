package com.typer.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Lifetime numbers behind the \"Statystyki\" card on the profile.")
public record ProfileStats(
        @Schema(description = "Bets placed, settled or not", example = "156") long predictions,
        @Schema(description = "Share of settled bets that came in, 0..1. Cancelled matches are left out of "
                + "the count entirely, and the field is null until something is settled", example = "0.57")
        Double accuracy,
        @Schema(description = "Points from every settled bet", example = "2340") long points
) {
}
