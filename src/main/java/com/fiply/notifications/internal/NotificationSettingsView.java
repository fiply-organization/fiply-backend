package com.fiply.notifications.internal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Which push notifications the player wants, one switch per kind of push. Everything is on "
        + "until they say otherwise.")
public record NotificationSettingsView(
        @Schema(description = "A match the player bet on has kicked off") boolean matchStart,
        @Schema(description = "Every goal in a match the player bet on") boolean matchGoals,
        @Schema(description = "How the player's bets on a match turned out, once it is settled")
        boolean matchResults,
        @Schema(description = "Somebody invited the player to be friends, or accepted the player's invitation")
        boolean friends,
        @Schema(description = "Somebody joined a group the player runs, with its code or by accepting an "
                + "invitation") boolean groups,
        @Schema(description = "A member of a group invited the player to join it") boolean groupInvites,
        @Schema(description = "The line-ups of a match the player bet on are out, so the scorer and assist bets "
                + "can still be changed before kickoff") boolean matchLineups,
        @Schema(description = "Ranks and seasons: the first rank of a season, a move to another metal, the start "
                + "of an act, its last days and its end") boolean ranks,
        @Schema(description = "The player earned the badge of a month") boolean badges
) {

    static NotificationSettingsView allowingEverything() {
        PushSwitches on = PushSwitches.allOn();
        return new NotificationSettingsView(on.matchStart(), on.matchGoals(), on.matchResults(), on.friends(),
                on.groups(), on.groupInvites(), on.matchLineups(), on.ranks(), on.badges());
    }
}
