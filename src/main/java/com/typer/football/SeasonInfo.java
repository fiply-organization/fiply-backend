package com.typer.football;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "The competition's current season: which year it is, when it starts and whether "
        + "it has one table you can read a winner off.")
public record SeasonInfo(
        @Schema(description = "Competition apiId") long leagueApiId,
        int year,
        @Schema(description = "26/27 for cross-year seasons, 2026 for calendar-year ones") String label,
        @Schema(description = "When the season starts, which is when season-long picks close. Taken from "
                + "the season's own start date, not from the fixtures we happen to have synced")
        OffsetDateTime startsAt,
        @Schema(description = "True only when the season has a table and that table is one table. False "
                + "for a cup, which publishes none, and false for a group stage, where rank restarts "
                + "in every group so first and last place mean nothing")
        boolean singleTable
) {
}
