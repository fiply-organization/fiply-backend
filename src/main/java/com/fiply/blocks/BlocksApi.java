package com.fiply.blocks;

import java.util.UUID;

public interface BlocksApi {

    boolean blockedEitherWay(UUID one, UUID other);

    boolean hasBlocked(UUID blockerId, UUID blockedId);
}
