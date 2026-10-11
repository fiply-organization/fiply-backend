package com.fiply.friends.internal;

import java.util.UUID;

record FriendshipNotice(UUID recipientId, UUID actorId, Kind kind) {

    enum Kind {
        INVITED,
        ACCEPTED
    }
}
