package com.fiply.friends.internal.port;

import com.fiply.users.Avatar;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface UserDirectoryPort {

    Map<UUID, PlayerProfile> profiles(Collection<UUID> userIds);

    boolean hasChosenNickname(UUID userId);

    boolean isActive(UUID userId);

    Optional<UUID> findPlayerByLogin(String login);

    record PlayerProfile(UUID userId, String login, Avatar avatar) {
    }
}
