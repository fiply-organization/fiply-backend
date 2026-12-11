package com.fiply.ranks.internal;

import com.fiply.ranks.RankTier;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;

@Schema(description = "The rank at the end of one day, for the form chart.")
public record RankFormDay(
        LocalDate date,
        @Schema(description = "Key of the rank season the day belongs to, e.g. 2027-SPRING; null during a "
                + "break. Every act starts with a reset, so a change of key is a reset, not a drop")
        @Nullable String seasonKey,
        @Schema(description = "Tier at the end of the day; null during a break") @Nullable RankTier tier,
        @Schema(description = "The bar out of 100, or while unranked settled bets out of the first-rank target "
                + "(15, or 1 in act 2 after a ranked act 1, as in RankView.progress); null during the "
                + "break") RankView.@Nullable Progress progress
) {
}
