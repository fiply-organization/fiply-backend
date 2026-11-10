package com.fiply.leaderboard.internal;

import com.fiply.users.Avatar;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

@Schema(description = "A group's standing.")
public record Leaderboard(
        @Schema(description = "The group this standing belongs to") UUID groupId,
        @Schema(description = "The one competition season the group standing is narrowed to; null when it "
                + "counts all the group's active seasons") Long leagueApiId,
        @Schema(description = "Season year of that competition season; null alongside leagueApiId") Integer seasonYear,
        @Schema(description = "True for a finished season's final standing, which no longer moves: its "
                + "members are the ones the group had when the season ended") boolean finished,
        @Schema(description = "Players by points, highest first; level players by accuracy, then by the "
                + "player's id, which never changes, so a rename never reorders a tie")
        List<Row> rows,
        @Schema(description = "Pass back as cursor to get the next page, null on the last one")
        String nextCursor,
        @Schema(description = "Pass back as cursor to get the rows just above this page, null on the first one. "
                + "Near the top that page is shorter rather than repeating rows")
        String previousCursor
) {

    @Schema(name = "LeaderboardRow", description = "One player's standing.")
    public record Row(
            UUID userId,
            String login,
            @Schema(description = "Avatar, null when the player has none") Avatar avatar,
            @Schema(description = "Place, 1-based. Players level on points share it and the next one skips "
                    + "ahead: 1, 1, 3", example = "1") int rank,
            @Schema(description = "Always null: movement is no longer tracked. Kept so the contract does not "
                    + "change", deprecated = true)
            Integer previousRank,
            @Schema(description = "Points from the group's active seasons, or from the one chosen, counted from "
                    + "when the group started tracking each of them") int points,
            @Schema(description = "Points divided by the most the settled bets in the same scope could have "
                    + "earned, 0..1; null until something is settled", example = "0.52") Double accuracy,
            @Schema(description = "True on the row of the player asking") boolean me
    ) {
    }
}
