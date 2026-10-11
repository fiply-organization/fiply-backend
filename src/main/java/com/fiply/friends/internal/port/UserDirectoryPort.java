package com.fiply.friends.internal.port;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface UserDirectoryPort {

    Map<UUID, PlayerProfile> profiles(Collection<UUID> userIds);

    boolean hasChosenNickname(UUID userId);

    boolean isActive(UUID userId);

    record PlayerProfile(UUID userId, String login, String avatarUrl) {
    }
}
