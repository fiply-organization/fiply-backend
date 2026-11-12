package com.fiply.notifications.internal.web;

import com.fiply.notifications.internal.PushSwitches;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Which push notifications to send. Every flag but groupInvites is required, so a client "
        + "always states the full picture rather than patching one of them blind. groupInvites came later and may be "
        + "left out, which keeps its current value, so an app that does not know it yet does not break.")
record NotificationSettingsRequest(
        @NotNull(message = "matchStart is required")
        Boolean matchStart,
        @NotNull(message = "matchGoals is required")
        Boolean matchGoals,
        @NotNull(message = "matchResults is required")
        Boolean matchResults,
        @NotNull(message = "friends is required")
        Boolean friends,
        @NotNull(message = "groups is required")
        Boolean groups,
        @Schema(description = "Leaving it out keeps the current value")
        Boolean groupInvites
) {

    PushSwitches switches() {
        return new PushSwitches(matchStart, matchGoals, matchResults, friends, groups, groupInvites);
    }
}
