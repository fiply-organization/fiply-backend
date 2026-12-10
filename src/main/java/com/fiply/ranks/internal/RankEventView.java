package com.fiply.ranks.internal;

import com.fiply.ranks.RankTier;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.time.OffsetDateTime;

@Schema(description = "Rank news to show the player once, e.g. in a congratulations modal, whether or not they get "
        + "push notifications. A rank that a later result correction takes back before the player saw it disappears "
        + "from the list.")
public record RankEventView(
        @Schema(description = "Id to send back as upTo once the event was shown", example = "42") long id,
        RankEventType type,
        @Schema(description = "Rank season act the event belongs to, e.g. 2027-SPRING") String seasonKey,
        @Schema(description = "Calendar year of the season", example = "2027") int year,
        @Schema(description = "1 or 2: the act of the season", example = "1") int act,
        @Schema(description = "Tier before a move to another metal; null for the other types")
        @Nullable RankTier previousTier,
        @Schema(description = "The new tier, or the final one of the act or season that ended") RankTier tier,
        @Schema(description = "When the bet that caused it was settled, or when the act ended") OffsetDateTime occurredAt,
        @Schema(description = "For ACT_ENDED and SEASON_ENDED the first day of the next act; null for the others. "
                + "Act 2 follows the Ekstraklasa fixtures, so it can still move by a few days")
        @Nullable LocalDate nextStartsOn
) {
}
