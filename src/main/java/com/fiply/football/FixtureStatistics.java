package com.fiply.football;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;

@Schema(description = "Match statistics per team. Providers publish them once the match kicks off, "
        + "so before that this comes back with available=false instead of 404. "
        + "Any single field is null when the provider does not cover it: expectedGoals is missing "
        + "for most competitions.")
public record FixtureStatistics(
        @Schema(description = "Fixture apiId") long fixtureApiId,
        @Schema(description = "False until the provider publishes anything for this match") boolean available,
        TeamStatistics home,
        TeamStatistics away
) {

    @Schema(description = "One team's statistics. Null fields mean the provider did not report that number.")
    public record TeamStatistics(
            TeamInfo team,
            @Schema(description = "Ball possession in percent") @Nullable Integer possession,
            @Schema(description = "Expected goals, only for competitions the provider covers") @Nullable BigDecimal expectedGoals,
            @Nullable Integer shotsTotal,
            @Nullable Integer shotsOnGoal,
            @Nullable Integer shotsOffGoal,
            @Nullable Integer shotsBlocked,
            @Nullable Integer goalkeeperSaves,
            @Nullable Integer cornerKicks,
            @Nullable Integer fouls,
            @Nullable Integer offsides,
            @Nullable Integer yellowCards,
            @Nullable Integer redCards,
            @Nullable Integer passesTotal,
            @Nullable Integer passesAccurate
    ) {
    }
}
