package com.typer.ranks.internal;

import com.typer.ranks.RankTier;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "How a finished rank season ended for the player.")
public record RankSeasonResult(
        RankSeasonView season,
        @Schema(description = "Tier held when the season closed; UNRANKED when the player never reached 15 "
                + "settled bets in it") RankTier tier,
        @Schema(description = "Highest tier reached in the season, null when never ranked") RankTier peakTier,
        int settledPredictions,
        @Schema(description = "Accuracy over the last 50 settled match bets when the season closed")
        Double accuracy
) {
}
