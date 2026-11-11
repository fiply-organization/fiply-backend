package com.fiply.moderation.internal;

import java.time.Duration;

public class ReportLimitException extends RuntimeException {

    private final transient Duration retryAfter;

    public ReportLimitException(int limit, Duration retryAfter) {
        super("A player may report at most " + limit + " players a day");
        this.retryAfter = retryAfter;
    }

    public Duration retryAfter() {
        return retryAfter;
    }
}
