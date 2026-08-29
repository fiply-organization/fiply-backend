package com.typer.groups.internal;

import org.springframework.dao.DataIntegrityViolationException;

public final class ConflictRetry {

    private ConflictRetry() {
    }

    public static void run(Runnable action) {
        try {
            action.run();
        } catch (DataIntegrityViolationException e) {
            action.run();
        }
    }
}
