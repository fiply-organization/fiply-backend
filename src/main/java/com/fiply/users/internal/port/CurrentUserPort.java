package com.fiply.users.internal.port;

import java.util.Optional;
import java.util.UUID;

public interface CurrentUserPort {

    UUID currentUserId();

    Optional<UUID> currentSessionId();
}
