package com.typer.notifications.internal.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Which push notifications to send. Every flag is required, so a client always "
        + "states the full picture rather than patching one of them blind.")
record NotificationSettingsRequest(
        @NotNull(message = "matchGoals is required")
        Boolean matchGoals,
        @NotNull(message = "matchResults is required")
        Boolean matchResults,
        @NotNull(message = "achievements is required")
        Boolean achievements
) {
}
