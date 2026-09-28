package com.typer.notifications.internal;

public record PushSwitches(boolean matchStart, boolean matchGoals, boolean matchResults, boolean friends,
                           boolean achievements) {

    public static PushSwitches allOn() {
        return new PushSwitches(true, true, true, true, true);
    }
}
