package com.fiply.notifications.internal.web;

import com.fiply.notifications.internal.PushSwitches;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Which push notifications to send. Every flag but groupInvites, matchLineups and ranks is "
        + "required, so a client always states the full picture rather than patching one of them blind. groupInvites, "
        + "matchLineups and ranks came later and may be left out, which keeps their current value, so an app that does "
        + "not know them yet does not break.")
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
        Boolean groupInvites,
        @Schema(description = "Leaving it out keeps the current value")
        Boolean matchLineups,
        @Schema(description = "Leaving it out keeps the current value")
        Boolean ranks
) {

    PushSwitches switches() {
        return new PushSwitches(matchStart, matchGoals, matchResults, friends, groups, groupInvites, matchLineups, ranks);
    }
}
