package com.fiply.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

@Schema(description = "How the players around you did on one match. Only the people you share a group "
        + "with are listed, and only once predictions lock at kickoff.")
public record MatchRanking(
        @Schema(description = "Fixture apiId") long fixtureId,
        @Schema(description = "True from kickoff onwards; rows stay empty until then") boolean locked,
        @Schema(description = "Ordered by whichever points apply, live ones while the match is on and "
                + "settled ones afterwards, then by bets placed. Empty when the match has not locked yet, "
                + "or when you placed no bet on it yourself")
        List<Row> rows,
        @Schema(description = "Pass back as cursor to get the next page, null on the last one")
        String nextCursor
) {

    @Schema(name = "MatchRankingRow", description = "One player's result on this match.")
    public record Row(
            UUID userId,
            String login,
            @Schema(description = "Avatar URL, null when the player has none") String avatar,
            @Schema(description = "Position in this ranking, 1-based") int rank,
            @Schema(description = "What this match did to the player's standing among these same peers, "
                    + "comparing their total points now against their total without this match. Null "
                    + "until the match is settled, and NEW for a player with no earlier settled bet")
            Trend trend,
            @Schema(description = "Bets this player placed on the match") int betsPlaced,
            @Schema(description = "Bets that could be placed") int betsTotal,
            @Schema(description = "Points from this match alone, not the player's total. Zero until the "
                    + "match is settled, because points are awarded once, at full time")
            int points,
            @Schema(description = "Points already banked as the match stands, so the card has a number to "
                    + "show while it is being played. Null once the match is settled, when points is the "
                    + "authoritative one. Counts the exact-score bet only: the provider gives us the "
                    + "running score, but scorers, assists and cards arrive with the match events at full "
                    + "time, so those three cannot be judged yet and contribute nothing rather than a "
                    + "guess. Rows are ordered by this number while it is present")
            Integer livePoints,
            @Schema(description = "True on the row of the player asking") boolean me
    ) {
    }

    @Schema(name = "MatchRankingTrend", description = "Direction of movement against the previous standing.")
    public enum Trend {
        UP, DOWN, SAME, NEW
    }
}
