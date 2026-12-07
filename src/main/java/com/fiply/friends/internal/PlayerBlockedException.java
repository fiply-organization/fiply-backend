package com.fiply.friends.internal;

import java.util.UUID;

public class PlayerBlockedException extends RuntimeException {

    public PlayerBlockedException(UUID otherId) {
        super("Player " + otherId + " is blocked by you");
    }
}
