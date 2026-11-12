package com.fiply.groups.internal;

import java.time.Duration;

public class GroupInviteLimitException extends RuntimeException {

    private final transient Duration retryAfter;

    public GroupInviteLimitException(Duration retryAfter) {
        super("A player may send at most " + GroupLimits.DAILY_INVITES + " group invitations a day");
        this.retryAfter = retryAfter;
    }

    public Duration retryAfter() {
        return retryAfter;
    }

    public int limit() {
        return GroupLimits.DAILY_INVITES;
    }
}
