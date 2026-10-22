package com.fiply.users.internal;

import java.util.UUID;

public class PlayerNotFoundException extends RuntimeException {

    public PlayerNotFoundException(UUID userId) {
        super("Player " + userId + " does not exist");
    }
}
