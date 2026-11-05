package com.fiply.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "Predictions and their settlement in numbers. Days are counted in the site's display zone.")
public record AdminPredictionStats(
        @Schema(description = "Match bets ever placed, one per bet type") long matchBets,
        @Schema(description = "Season market picks ever placed") long seasonPicks,
        @Schema(description = "Players who placed or changed a prediction in the last 7 days") long activePlayers7Days,
        @Schema(description = "Players who placed or changed a prediction in the last 30 days") long activePlayers30Days,
        @Schema(description = "Matches kicked off more than three hours ago that still have unsettled bets")
        long matchesAwaitingSettlement,
        @Schema(description = "The unsettled bets on those matches") long betsAwaitingSettlement,
        @Schema(description = "Bets held by a postponed match") long betsHeld,
        @Schema(description = "Bets settled VOID in the last 30 days") long voidLast30Days,
        @Schema(description = "Season market picks still open") long seasonPicksPending,
        @Schema(description = "Predictions placed per day over the last 30 days, oldest first, days without one "
                + "included")
        List<Day> perDay
) {

    @Schema(name = "AdminPredictionDay")
    public record Day(LocalDate day, long matchBets, long seasonPicks) {
    }
}
