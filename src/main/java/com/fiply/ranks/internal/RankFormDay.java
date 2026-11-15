package com.fiply.ranks.internal;

import com.fiply.ranks.RankTier;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;

@Schema(description = "The rank at the end of one day, for the form chart.")
public record RankFormDay(
        LocalDate date,
        @Schema(description = "Key of the rank season the day belongs to, e.g. 2026-AUTUMN; null during the July "
                + "break. Every season starts from scratch, so a change of key is a reset, not a drop")
        @Nullable String seasonKey,
        @Schema(description = "Tier at the end of the day; null during the July break") @Nullable RankTier tier,
        @Schema(description = "The bar out of 100, or settled bets out of 15 while unranked; null during the "
                + "July break") RankView.@Nullable Progress progress
) {
}
