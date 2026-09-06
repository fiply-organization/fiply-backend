package com.typer.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "One competition's row in the season-long tab: how many of its markets the caller "
        + "has picked and when picks close.")
public record SeasonMarketRow(
        @Schema(description = "Competition apiId") long leagueApiId,
        int seasonYear,
        @Schema(description = "26/27 for cross-year seasons, 2026 for calendar-year ones") String seasonLabel,
        @Schema(description = "Markets the caller has picked here, counted out of betsTotal") int betsPlaced,
        @Schema(description = "Markets that still count towards a full card here: the ones open, the ones "
                + "already resolved, and the ones the caller picked. A market whose deadline passed unpicked "
                + "drops out of both numbers, so the row never shows a total the caller can no longer reach")
        int betsTotal,
        @Schema(description = "The soonest deadline still ahead across this competition's open markets. "
                + "Deadlines are per market, not per competition: a European competition keeps the two "
                + "markets its final settles open until the bracket is drawn, long after the rest closed. "
                + "Null once nothing here is open")
        OffsetDateTime deadline
) {
}
