package com.fiply.friends.internal;

import java.util.UUID;

public class UnknownPlayerException extends RuntimeException {

    public UnknownPlayerException(UUID userId) {
        super("No player " + userId);
    }
}
