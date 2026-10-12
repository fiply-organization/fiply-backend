package com.fiply.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "What the competition's season picks look like after a save.")
public record SeasonPicksSummary(
        @Schema(description = "Competition apiId") long leagueApiId,
        int seasonYear,
        String seasonLabel,
        @Schema(description = "Markets picked after this request. A market left out of the request keeps its "
                + "pick: a pick can be changed, never withdrawn") int betsPlaced,
        @Schema(description = "Markets offered here that have opened, counted the same way as "
                + "SeasonMarketSummary.betsTotal: a league offers six, a cup six (a World Cup too: its groups lead to a final), a "
                + "competition of groups alone with no knockout four, and a "
                + "European competition six until the knockout play-offs end, eight after")
        int betsTotal
) {
}
