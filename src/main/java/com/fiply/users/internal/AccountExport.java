package com.fiply.users.internal;

import com.fiply.users.Avatar;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.OffsetDateTime;
import java.util.Map;

@Schema(description = "Everything this service holds about the signed-in player, in one response.")
public record AccountExport(
        @Schema(description = "When the export was produced") OffsetDateTime exportedAt,
        @Schema(description = "The account itself") Account account,
        @Schema(description = "One entry per part of the product that keeps something about the player, keyed "
                + "predictions (bets, points and statistics), groups, friends, achievements, rank (the rank, "
                + "its history and finished seasons) and notifications (settings and devices, never the device "
                + "tokens). A part with nothing to say still appears, empty")
        Map<String, Object> data
) {

    @Schema(description = "The account record.")
    public record Account(
            String id,
            String login,
            String email,
            @Nullable Avatar avatar,
            String language,
            int points,
            OffsetDateTime createdAt) {
    }
}
