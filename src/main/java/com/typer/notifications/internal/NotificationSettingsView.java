package com.typer.notifications.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "Which push notifications the player wants, one switch per kind of push. Everything is on "
        + "until they say otherwise.")
public record NotificationSettingsView(
        @Schema(description = "A match the player bet on has kicked off") boolean matchStart,
        @Schema(description = "Every goal in a match the player bet on") boolean matchGoals,
        @Schema(description = "How the player's bets on a match turned out, once it is settled")
        boolean matchResults,
        @Schema(description = "Somebody invited the player to be friends, or accepted the player's invitation")
        boolean friends,
        @Schema(description = "Somebody joined a group the player runs, with its code") boolean groups,
        @Schema(description = "Push is silenced right now, whatever the categories say") boolean muted,
        @Schema(description = "When the silence lifts by itself; null while muted means indefinitely")
        OffsetDateTime mutedUntil
) {

    static NotificationSettingsView allowingEverything() {
        PushSwitches on = PushSwitches.allOn();
        return new NotificationSettingsView(on.matchStart(), on.matchGoals(), on.matchResults(), on.friends(),
                on.groups(), false, null);
    }
}
