package com.fiply.friends.internal;

import org.springframework.dao.DataIntegrityViolationException;

import java.util.function.Supplier;

public final class ConflictRetry {

    private ConflictRetry() {
    }

    public static <T> T call(Supplier<T> action) {
        try {
            return action.get();
        } catch (DataIntegrityViolationException e) {
            return action.get();
        }
    }
}
