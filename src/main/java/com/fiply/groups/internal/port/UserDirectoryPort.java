package com.fiply.groups.internal.port;

import com.fiply.users.Avatar;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface UserDirectoryPort {

    Map<UUID, PlayerProfile> profiles(Collection<UUID> userIds);

    boolean hasChosenNickname(UUID userId);

    Set<UUID> playersCreatedBefore(OffsetDateTime createdBefore, Collection<UUID> among);

    record PlayerProfile(UUID id, String login, Avatar avatar) {
    }
}
