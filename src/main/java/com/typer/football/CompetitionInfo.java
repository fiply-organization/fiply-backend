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
                example = "26/27") String seasonLabel,
        @Schema(description = "True when the current season publishes a table, so the standings tab has "
                + "something to show. Read this rather than type: the provider calls the Champions League "
                + "a League and a domestic cup a Cup, which says nothing about what has been published")
        boolean hasTable,
        @Schema(description = "True when the current season already has knockout fixtures, named by the "
                + "provider's round. False before the bracket is drawn, which is the honest answer: we "
                + "learn the rounds from the fixtures themselves")
        boolean hasKnockout,
        @Schema(description = "True when this competition ends in a final, and unlike hasKnockout it says so "
                + "from the first day of the season, before any bracket exists. Read it to word a question "
                + "about second place: where this is true second place means the losing finalist, where it "
                + "is false it means the runner-up of the table")
        boolean decidedByFinal,
        @Schema(description = "How far the current season has got, null when no season is marked current")
        SeasonProgress progress
) {
}
