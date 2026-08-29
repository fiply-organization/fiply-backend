package com.typer.users.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.Map;

@Schema(description = "Everything this service holds about the signed-in player, in one response.")
public record AccountExport(
        @Schema(description = "When the export was produced") OffsetDateTime exportedAt,
        @Schema(description = "The account itself") Account account,
        @Schema(description = "One entry per part of the product that keeps something about the player: "
                + "their bets, the groups they belong to. A part with nothing to say still appears, empty")
        Map<String, Object> data
) {

    @Schema(description = "The account record.")
    public record Account(
            String id,
            String login,
            String email,
            String avatarUrl,
            String language,
            int points,
            OffsetDateTime createdAt) {
    }
}
