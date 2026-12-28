package com.fiply.predictions.internal.port;

import com.fiply.users.Avatar;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface UserDirectoryPort {

    Map<UUID, PlayerProfile> profiles(Collection<UUID> userIds);

    boolean hasChosenNickname(UUID userId);

    boolean isActive(UUID userId);

    Set<UUID> demoPlayerIds();

    Set<UUID> accountsCreatedBetween(OffsetDateTime from, OffsetDateTime until);

    record PlayerProfile(UUID id, String login, Avatar avatar) {
    }
}
