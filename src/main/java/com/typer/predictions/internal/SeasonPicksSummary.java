package com.typer.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "What the competition's season picks look like after a save.")
public record SeasonPicksSummary(
        @Schema(description = "Competition apiId") long leagueApiId,
        int seasonYear,
        String seasonLabel,
        @Schema(description = "Markets picked after this request; omitting a market removes it") int betsPlaced,
        @Schema(description = "Markets offered for this competition: seven for a league, six for a cup, "
                + "four for a group stage")
        int betsTotal
) {
}
