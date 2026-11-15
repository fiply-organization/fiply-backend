package com.fiply.ranks.internal;

import com.fiply.ranks.RankTier;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.OffsetDateTime;

@Schema(description = "One step on the ladder, newest first. Only changes are recorded, so a run of "
        + "matches that left the tier alone leaves no rows behind. Every season opens with its own FIRST.")
public record RankHistoryEntry(
        @Schema(description = "Rank season the change belongs to, e.g. 2026-AUTUMN") String seasonKey,
        @Schema(description = "Tier held before this change, null for the first rank of a season")
        @Nullable RankTier previousTier,
        RankTier tier,
        @Schema(description = "FIRST, UP or DOWN") RankDirection direction,
        @Schema(description = "The bar right after the change: 0 after a promotion, 75 after a demotion")
        int rating,
        @Schema(description = "When the bet that caused the change was settled") OffsetDateTime changedAt
) {
}
