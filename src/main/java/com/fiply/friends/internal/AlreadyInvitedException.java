package com.fiply.friends.internal;

import java.util.UUID;

public class AlreadyInvitedException extends RuntimeException {

    public AlreadyInvitedException(UUID otherId) {
        super("Player " + otherId + " has already been invited and has not answered yet");
    }
}
