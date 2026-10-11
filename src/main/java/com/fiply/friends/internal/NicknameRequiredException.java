package com.fiply.friends.internal;

import java.util.UUID;

public class NicknameRequiredException extends RuntimeException {

    public NicknameRequiredException(UUID userId) {
        super("Player " + userId + " has to choose a nickname before others can see them");
    }
}
