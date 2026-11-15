package com.fiply.achievements.internal;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.OffsetDateTime;

@Schema(description = "One badge as the profile shows it. Every badge is listed, earned or not, so the "
        + "screen can show what there is left to chase.")
public record AchievementView(
        @Schema(description = "Stable identifier; the label and the artwork belong to the app") Achievement code,
        boolean unlocked,
        @Schema(description = "When it was earned, null while it is not") @Nullable OffsetDateTime unlockedAt,
        @Schema(description = "How far the player is, capped at target so a bar never runs past its end")
        long progress,
        @Schema(description = "What progress has to reach") long target
) {
}
