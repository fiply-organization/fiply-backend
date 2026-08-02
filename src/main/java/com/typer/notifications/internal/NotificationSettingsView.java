package com.typer.notifications.internal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Which push notifications the player wants. Everything is on until they say otherwise.")
public record NotificationSettingsView(
        @Schema(description = "Every goal in a match the player bet on") boolean matchGoals,
        @Schema(description = "How the player's bets on a match turned out, once it is settled")
        boolean matchResults
) {
}
