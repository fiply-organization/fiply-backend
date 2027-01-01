package com.fiply.achievements.internal;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.OffsetDateTime;

public record AchievementLevel(
        @Schema(description = "Progress that earns this level. Kept in the server's settings, so never store it in "
                + "the app", example = "30")
        int threshold,
        @Schema(description = "When the level was earned; null while it is not. Levels reached before achievements "
                + "existed carry the moment the server first awarded them")
        @Nullable OffsetDateTime earnedAt
) {
}
