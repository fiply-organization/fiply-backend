package com.fiply.ranks.internal;

import com.fiply.ranks.RankTier;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

@Schema(description = "How a finished rank season ended for the player.")
public record RankSeasonResult(
        RankSeasonView season,
        @Schema(description = "Tier held when the season closed; UNRANKED when the player never reached 15 "
                + "settled bets in it") RankTier tier,
        @Schema(description = "Highest tier reached in the season, null when never ranked") @Nullable RankTier peakTier,
        int settledPredictions,
        @Schema(description = "Accuracy over the rank window (the latest windowSize settled match bets) "
                + "when the season closed")
        @Nullable Double accuracy
) {
}
