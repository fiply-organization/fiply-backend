package com.typer.users.internal;

import java.time.Duration;

public class ExportRequestedTooSoonException extends RuntimeException {

    private final transient Duration retryAfter;

    public ExportRequestedTooSoonException(Duration retryAfter) {
        super("An export link was sent a moment ago, check the mailbox before asking again");
        this.retryAfter = retryAfter;
    }

    public Duration retryAfter() {
        return retryAfter;
    }
}
