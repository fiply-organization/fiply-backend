package com.fiply.achievements.internal;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.OffsetDateTime;
import java.util.List;

@Schema(description = "The running monthly challenge and every monthly badge the player has earned")
public record BadgesView(
        @Schema(description = "Challenge of the running month; null when the month has none. Later months are never "
                + "sent before they start")
        @Nullable CurrentBadge current,
        @Schema(description = "Earned badges, newest month first, including the running month once it is earned")
        List<EarnedBadge> earned
) {

    public record CurrentBadge(
            @Schema(description = "Month of the challenge", example = "2027-01") String key,
            @Schema(example = "football") String sport,
            BadgeChallengeType type,
            @Schema(description = "What progress has to reach", example = "10") int target,
            @Schema(description = "Never above target, and equal to it once the badge is earned", example = "7")
            int progress,
            @Schema(description = "When the badge was earned; null while it is not")
            @Nullable OffsetDateTime earnedAt,
            @Schema(description = "First moment of the next month in the app's zone; matches kicking off before it "
                    + "count, also when they are settled later", example = "2027-02-01T00:00:00+01:00")
            OffsetDateTime endsAt
    ) {
    }

    public record EarnedBadge(
            @Schema(description = "Month of the challenge", example = "2027-01") String key,
            @Schema(example = "football") String sport,
            BadgeChallengeType type,
            @Schema(description = "Target the badge was earned at", example = "10") int target,
            OffsetDateTime earnedAt,
            @Schema(description = "False until the app sends the key to /seen") boolean seen
    ) {
    }
}
