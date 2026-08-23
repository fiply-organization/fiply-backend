package com.typer.football;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A league or cup, with its current season.")
public record CompetitionInfo(
        @Schema(description = "Competition apiId (API-Football league id)") long apiId,
        String name,
        @Schema(description = "League or Cup") String type,
        String logo,
        String countryName,
        String countryFlag,
        @Schema(description = "Year of the current season, null when no season is marked current") Integer seasonYear,
        @Schema(description = "Season label: 26/27 for cross-year seasons, 2026 for calendar-year ones",
                example = "26/27") String seasonLabel
) {
}
