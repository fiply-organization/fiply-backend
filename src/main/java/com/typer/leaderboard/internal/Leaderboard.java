package com.typer.leaderboard.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

@Schema(description = "Standing by total points, either across everyone or inside one group.")
public record Leaderboard(
        @Schema(description = "Group the standing is limited to, null for the global one") UUID groupId,
        @Schema(description = "Players ranked by total points, highest first") List<Row> rows,
        @Schema(description = "Pass back as cursor to get the next page, null on the last one")
        String nextCursor
) {

    @Schema(name = "LeaderboardRow", description = "One player's standing.")
    public record Row(
            UUID userId,
            String login,
            @Schema(description = "Avatar URL, null when the player has none") String avatar,
            @Schema(description = "Place, 1-based. Players level on points share it and the next one skips "
                    + "ahead: 1, 1, 3", example = "1") int rank,
            @Schema(description = "Where the player stood at the last daily snapshot, counted the same way, "
                    + "so the badge can show movement. Null when they were not in that snapshot, which is "
                    + "what a player joining since yesterday looks like. Compare it with rank yourself: a "
                    + "smaller previousRank means they have dropped")
            Integer previousRank,
            @Schema(description = "Total points across everything the player has bet on") int points,
            @Schema(description = "True on the row of the player asking") boolean me
    ) {
    }
}
