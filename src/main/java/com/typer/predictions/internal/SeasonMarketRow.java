package com.typer.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "One competition's row in the season-long tab: how many of its markets the caller "
        + "has picked and when picks close.")
public record SeasonMarketRow(
        @Schema(description = "Competition apiId") long leagueApiId,
        int seasonYear,
        @Schema(description = "26/27 for cross-year seasons, 2026 for calendar-year ones") String seasonLabel,
        @Schema(description = "Markets the caller has picked here") int betsPlaced,
        @Schema(description = "Markets offered: six for a league, four for a cup, which has no table")
        int betsTotal,
        @Schema(description = "Picks close at midnight of the season's start date, taken from the season "
                + "itself rather than from the fixtures we happen to have synced. All markets of a "
                + "competition share it, so there is one deadline per row. Null when the season carries no "
                + "start date yet")
        OffsetDateTime deadline
) {
}
