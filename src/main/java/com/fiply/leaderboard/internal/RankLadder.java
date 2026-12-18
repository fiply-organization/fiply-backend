package com.fiply.leaderboard.internal;

import com.fiply.ranks.RankTier;
import com.fiply.users.Avatar;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

@Schema(description = "Players on the rank ladder of the current rank season (the one that just ended, during the "
        + "break): by tier from the top, inside a tier by the bar, then by accuracy. Players with no rank yet come "
        + "last as UNRANKED, ordered by settled bets. Everyone with a settled match bet in the season is on it, and "
        + "the player asking always is, at the very bottom when they have none.")
public record RankLadder(
        @Schema(description = "Sport of the ladder", example = "football") String sport,
        @Schema(description = "The rank season the ladder belongs to", example = "2026-AUTUMN") String seasonKey,
        @Schema(description = "Rows on the ladder in this scope, the player asking included") int total,
        List<Row> rows,
        @Schema(description = "Pass back as cursor for the rows above this page, null on the first one")
        @Nullable String previousCursor,
        @Schema(description = "Pass back as cursor for the rows below this page, null on the last one")
        @Nullable String nextCursor
) {

    @Schema(name = "RankLadderRow", description = "One player on the ladder.")
    public record Row(
            UUID userId,
            @Nullable String login,
            @Schema(description = "Avatar, null when the player has none") @Nullable Avatar avatar,
            RankTier tier,
            @Schema(description = "The bar the player's rank card shows: out of 100 when ranked, settled bets "
                    + "out of 15 while unranked (out of 1 in act 2 after a ranked act 1)") Progress progress,
            @Schema(description = "Uncapped Fiply Elite score, the same number as RankView.eliteScore: set on MASTER "
                    + "rows and on Diamond V rows of players in the Fiply Elite pool, null otherwise. It orders "
                    + "both tiers", example = "312") @Nullable Integer eliteScore,
            @Schema(description = "Accuracy over the rank window (the latest settled match bets of the season, as many "
                    + "as the rank card's windowSize), 0..1, the one the rank card shows; null before the first one", example = "0.31") @Nullable Double accuracy,
            @Schema(description = "Place on the whole ladder in this scope, 1-based", example = "42") int position,
            @Schema(description = "Place inside the tier, 1-based, restarting in every tier and "
                    + "counted over the same scope as position, so with scope=FRIENDS only among friends",
                    example = "3")
            int placeInTier,
            @Schema(description = "Always null: movement is no longer tracked. Kept so the contract does "
                    + "not change", deprecated = true) @Nullable Integer previousPosition,
            @Schema(description = "True on the row of the player asking") boolean me
    ) {
    }

    @Schema(name = "RankLadderProgress", description = "The same numbers as RankView.progress.")
    public record Progress(int current, int target) {
    }
}
