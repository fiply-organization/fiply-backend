package com.fiply.football;

import io.swagger.v3.oas.annotations.media.Schema;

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
            @Schema(description = "Ball possession in percent") Integer possession,
            @Schema(description = "Expected goals, only for competitions the provider covers") BigDecimal expectedGoals,
            Integer shotsTotal,
            Integer shotsOnGoal,
            Integer shotsOffGoal,
            Integer shotsBlocked,
            Integer goalkeeperSaves,
            Integer cornerKicks,
            Integer fouls,
            Integer offsides,
            Integer yellowCards,
            Integer redCards,
            Integer passesTotal,
            Integer passesAccurate
    ) {
    }
}
