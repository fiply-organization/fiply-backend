package com.fiply.achievements.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.List;

@Schema(description = "Monthly badges a player has earned, newest month first")
public record PlayerBadgesView(List<PlayerEarnedBadge> earned) {

    public record PlayerEarnedBadge(
            @Schema(description = "Month of the challenge", example = "2027-01") String key,
            @Schema(example = "football") String sport,
            BadgeChallengeType type,
            @Schema(description = "Target the badge was earned at", example = "10") int target,
            OffsetDateTime earnedAt
    ) {
    }
}
