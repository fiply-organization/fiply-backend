package com.typer.ranks.internal;

import com.typer.ranks.RankTier;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.time.OffsetDateTime;

@Schema(description = "The player's standing on the rank ladder in the current rank season (or the one that just "
        + "ended, during the break). The bar is progress inside the division and moves with the player's own "
        + "accuracy over the last 50 settled match bets: it climbs while their form beats what the division "
        + "expects and falls while it does not. Past 100 the player moves up a division and starts at 0; below 0 "
        + "they move down one and start at 75.")
public record RankView(
        @Schema(description = "Sport the rank belongs to; only football today", example = "football") String sport,
        RankTier tier,
        @Schema(description = "The bar, 0..100, the same number as progress.current once ranked; 0 while unranked")
        int rating,
        @Schema(description = "Ranked: the bar out of 100. Unranked: settled bets towards the first rank, "
                + "out of 15") Progress progress,
        @Schema(description = "Settled match bets in this season, void ones excluded") int settledPredictions,
        @Schema(description = "Points divided by the most they could earn over the last 50 settled match bets, "
                + "0..1; null before the first one", example = "0.31")
        Double accuracy,
        @Schema(description = "When the tier last changed in this season, null before the first rank")
        OffsetDateTime changedAt,
        @Schema(description = "Highest tier reached this season, null before the first rank") RankTier peakTier,
        RankSeasonView season,
        @Schema(description = "When the next rank season starts") LocalDate nextSeasonStartsOn
) {

    @Schema(description = "Progress inside the current tier.")
    public record Progress(int current, int target) {
    }
}
