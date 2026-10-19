package com.fiply.friends.internal;

import java.util.UUID;

public class AlreadyFriendsException extends RuntimeException {

    public AlreadyFriendsException(UUID otherId) {
        super("Already friends with " + otherId + ", there is no invitation to remove");
    }
}
