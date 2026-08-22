package com.typer.ranks.internal;

import com.typer.ranks.RankTier;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "One step on the ladder, newest first. Only changes are recorded, so a run of "
        + "matches that left the tier alone leaves no rows behind.")
public record RankHistoryEntry(
        @Schema(description = "Tier held before this change, null for the very first rank") RankTier previousTier,
        RankTier tier,
        @Schema(description = "FIRST, UP or DOWN") RankDirection direction,
        @Schema(description = "Rating at the moment of the change") int rating,
        OffsetDateTime changedAt
) {
}
