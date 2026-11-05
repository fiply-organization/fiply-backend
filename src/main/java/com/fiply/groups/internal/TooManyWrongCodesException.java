package com.fiply.groups.internal;

import java.time.Duration;

public class TooManyWrongCodesException extends RuntimeException {

    private final transient Duration retryAfter;

    public TooManyWrongCodesException(Duration retryAfter) {
        super("Too many wrong invite codes in a row, try again later");
        this.retryAfter = retryAfter;
    }

    public Duration retryAfter() {
        return retryAfter;
    }

    public int limit() {
        return GroupLimits.WRONG_CODES_IN_A_ROW;
    }
}
