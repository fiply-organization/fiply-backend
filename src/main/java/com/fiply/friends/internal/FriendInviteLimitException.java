package com.fiply.friends.internal;

import java.time.Duration;

public class FriendInviteLimitException extends RuntimeException {

    private final transient Duration retryAfter;

    public FriendInviteLimitException(int limit, Duration retryAfter) {
        super("A player may send at most " + limit + " friend invitations a day");
        this.retryAfter = retryAfter;
    }

    public Duration retryAfter() {
        return retryAfter;
    }
}
