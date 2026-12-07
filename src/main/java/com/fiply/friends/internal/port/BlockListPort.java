package com.fiply.friends.internal.port;

import java.util.UUID;

public interface BlockListPort {

    boolean blockedEitherWay(UUID one, UUID other);

    boolean hasBlocked(UUID blockerId, UUID blockedId);
}
