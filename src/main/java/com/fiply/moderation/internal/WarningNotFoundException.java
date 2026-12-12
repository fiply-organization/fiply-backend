package com.fiply.moderation.internal;

import java.util.UUID;

public class WarningNotFoundException extends RuntimeException {

    public WarningNotFoundException(UUID warningId) {
        super("No warning " + warningId + " for this player");
    }
}
