package com.fiply.achievements.internal;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.OffsetDateTime;
import java.util.List;

@Schema(description = "Achievements of a player with at least one level earned")
public record PlayerAchievementsView(List<PlayerAchievement> achievements) {

    public record PlayerAchievement(
            AchievementKey key,
            @Schema(description = "Sport of the achievement; null for a general one, which counts every sport",
                    example = "football")
            @Nullable String sport,
            @Schema(description = "Highest level earned, at least 1", example = "2") int level,
            @Schema(description = "The earned levels only, from the first one, so their number equals level")
            List<PlayerAchievementLevel> levels
    ) {
    }

    public record PlayerAchievementLevel(
            @Schema(description = "Progress that earns this level", example = "30") int threshold,
            OffsetDateTime earnedAt
    ) {
    }
}
