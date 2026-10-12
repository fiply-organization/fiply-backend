package com.fiply.moderation.internal.port;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface UserDirectoryPort {

    Map<UUID, String> logins(Collection<UUID> userIds);

    boolean isActive(UUID userId);
}
