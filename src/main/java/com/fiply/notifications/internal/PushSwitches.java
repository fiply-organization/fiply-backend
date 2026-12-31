package com.fiply.notifications.internal;

public record PushSwitches(boolean matchStart, boolean matchGoals, boolean matchResults, boolean friends,
                           boolean groups, Boolean groupInvites, Boolean matchLineups,
                           Boolean ranks, Boolean badges) {

    public static PushSwitches allOn() {
        return new PushSwitches(true, true, true, true, true, true, true, true, true);
    }
}
