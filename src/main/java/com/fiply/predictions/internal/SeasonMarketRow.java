package com.fiply.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.OffsetDateTime;

@Schema(description = "One competition's row in the season-long tab: how many of its markets the caller "
        + "has picked, when picks close and, once markets settle, how the picks did.")
public record SeasonMarketRow(
        @Schema(description = "Competition apiId") long leagueApiId,
        int seasonYear,
        @Schema(description = "26/27 for cross-year seasons, 2026 for calendar-year ones") String seasonLabel,
        @Schema(description = "Markets the caller has picked here, counted out of betsTotal") int betsPlaced,
        @Schema(description = "Every market offered here that has opened: open, closed and resolved alike, so a "
                + "row past its deadline with nothing picked reads 0 of 6. A market not open yet (UPCOMING) is "
                + "left out until it opens, which is how a European competition goes from 6 to 8")
        int betsTotal,
        @Schema(description = "The soonest deadline still ahead across this competition's open markets. "
                + "Deadlines are per market, not per competition: a European competition keeps the two "
                + "markets its final settles open until the last 16 kicks off, long after the rest closed. "
                + "Null when no open market has a known deadline; deadlineUnknown tells that apart from "
                + "nothing being open")
        @Nullable OffsetDateTime deadline,
        @Schema(description = "True when a market here is open but its deadline is not known yet, so the row "
                + "is open with nothing to count down to. False when nothing is open or every open market has "
                + "a deadline")
        boolean deadlineUnknown,
        @Schema(description = "Every market offered here has been settled, a voided market included")
        boolean resolved,
        @Schema(description = "How many of the caller's picks here hit, counted over the settled ones; null "
                + "until at least one of them is settled")
        @Nullable Integer hits,
        @Schema(description = "Points the caller's settled picks here earned; null until at least one of them "
                + "is settled")
        @Nullable Integer points
) {
}
