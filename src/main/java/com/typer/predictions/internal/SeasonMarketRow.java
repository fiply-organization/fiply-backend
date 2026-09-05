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
        @Schema(description = "Markets offered here: seven for a league, six for a cup, which relegates "
                + "nobody, four for a group stage, where rank restarts in every group")
        int betsTotal,
        @Schema(description = "Picks close when the season starts: midnight of the season's start date, or "
                + "the earliest kickoff we have synced when the provider carries no start date. All markets "
                + "of a competition share it, so there is one deadline per row. Null when neither is known "
                + "yet")
        OffsetDateTime deadline
) {
}
