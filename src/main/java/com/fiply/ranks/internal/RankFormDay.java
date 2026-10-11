package com.fiply.ranks.internal;

import com.fiply.ranks.RankTier;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;

@Schema(description = "The rank at the end of one day, for the seven-day chart.")
public record RankFormDay(
        LocalDate date,
        @Schema(description = "Tier at the end of the day; null for a day outside the season") RankTier tier,
        @Schema(description = "The bar out of 100, or settled bets out of 15 while unranked; null outside the "
                + "season") RankView.Progress progress
) {
}
