package com.typer.football;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "The competition's current season: which year it is, when it starts and whether it has a table.")
public record SeasonInfo(
        @Schema(description = "Competition apiId") long leagueApiId,
        int year,
        @Schema(description = "26/27 for cross-year seasons, 2026 for calendar-year ones") String label,
        @Schema(description = "When the season starts, which is when season-long picks close. Taken from "
                + "the season's own start date, not from the fixtures we happen to have synced")
        OffsetDateTime startsAt,
        @Schema(description = "False for cups, which never publish a table") boolean hasStandings
) {
}
