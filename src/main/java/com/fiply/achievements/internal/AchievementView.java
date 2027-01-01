package com.fiply.achievements.internal;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.util.List;

@Schema(description = "One achievement. Its name, artwork and colours belong to the app")
public record AchievementView(
        AchievementKey key,
        @Schema(description = "Sport of the achievement; null for a general one, which counts every sport",
                example = "football")
        @Nullable String sport,
        @Schema(description = "The player's whole count, not capped at any threshold", example = "36") int progress,
        @Schema(description = "Highest level earned, 0 before the first. It never goes down, so after a corrected "
                + "result progress can be below the threshold of this level", example = "2")
        int level,
        @Schema(description = "Highest level the app has reported to /seen, 0 before the first. A level above it is "
                + "new", example = "1")
        int seenLevel,
        @Schema(description = "All levels from the first one, 1 to 7 of them. The next one to earn is levels[level], "
                + "and there is none when level equals its length")
        List<AchievementLevel> levels
) {
}
