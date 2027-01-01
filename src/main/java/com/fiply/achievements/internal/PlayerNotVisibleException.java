package com.fiply.achievements.internal;

import java.util.UUID;

public class PlayerNotVisibleException extends RuntimeException {

    public PlayerNotVisibleException(UUID userId) {
        super("Player " + userId + " does not exist");
    }
}
