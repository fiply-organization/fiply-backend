package com.fiply.petitions.internal;

import java.time.Duration;

public class PetitionMailBudgetSpentException extends RuntimeException {

    private final transient Duration retryAfter;

    public PetitionMailBudgetSpentException(Duration retryAfter) {
        super("Too many signatures right now, try again later");
        this.retryAfter = retryAfter;
    }

    public Duration retryAfter() {
        return retryAfter;
    }
}
