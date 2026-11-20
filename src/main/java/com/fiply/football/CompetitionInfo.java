package com.fiply.football;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

@Schema(description = "A league or cup, with its current season.")
public record CompetitionInfo(
        @Schema(description = "Competition apiId (API-Football league id)") long apiId,
        String name,
        @Schema(description = "League or Cup") String type,
        @Nullable String logo,
        String countryName,
        @Nullable String countryFlag,
        @Schema(description = "Year of the current season, null when no season is marked current") @Nullable Integer seasonYear,
        @Schema(description = "Season label: 26/27 for cross-year seasons, 2026 for calendar-year ones",
                example = "26/27") @Nullable String seasonLabel,
        @Schema(description = "True when the current season publishes a table, so the standings tab has "
                + "something to show. Read this rather than type: the provider calls both the Champions League "
                + "and a domestic cup a Cup, which says nothing about what has been published")
        boolean hasTable,
        @Schema(description = "True when the current season is played in one table, false for a group stage "
                + "such as the World Cup's or the Nations League's, where rank restarts in every group. Counted "
                + "from the distinct groupLabel values of the published table; before it is published this falls "
                + "back to the competition type, so a cup reads false")
        boolean singleTable,
        @Schema(description = "True when the current season already has knockout fixtures, named by the "
                + "provider's round. False before the bracket is drawn, which is the honest answer: we "
                + "learn the rounds from the fixtures themselves")
        boolean hasKnockout,
        @Schema(description = "True when this competition ends in a final, and unlike hasKnockout it says so "
                + "from the first day of the season, before any bracket exists. Only where this is true is "
                + "there a RUNNER_UP market, and it means the losing finalist; a league has no such market")
        boolean decidedByFinal,
        @Schema(description = "How far the current season has got, null when no season is marked current")
        @Nullable SeasonProgress progress,
        @Schema(description = "Year of the previous season or edition, the one the standings, bracket and leaders "
                + "endpoints serve when given it as season. Null when we hold none, which is when the season "
                + "switch has nothing to offer")
        @Nullable Integer previousSeasonYear,
        @Schema(description = "Label of the previous season, in the same form as seasonLabel, null with "
                + "previousSeasonYear", example = "25/26")
        @Nullable String previousSeasonLabel,
        @Schema(description = "True for a national-team finals tournament (World Cup, Euro, Copa America), "
                + "which goes by its year. False for club competitions and for the Nations League, which runs "
                + "across two years like a club season. Read this rather than the shape of seasonLabel")
        boolean nationalTeamTournament
) {
}
