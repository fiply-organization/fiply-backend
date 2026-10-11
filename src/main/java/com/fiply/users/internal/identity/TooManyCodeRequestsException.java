package com.fiply.users.internal.identity;

import java.time.Duration;

public class TooManyCodeRequestsException extends RuntimeException {

    private final transient Duration retryAfter;

    public TooManyCodeRequestsException(Duration retryAfter) {
        super("Too many codes requested for this address");
        this.retryAfter = retryAfter;
    }

    public Duration retryAfter() {
        return retryAfter;
    }
}
