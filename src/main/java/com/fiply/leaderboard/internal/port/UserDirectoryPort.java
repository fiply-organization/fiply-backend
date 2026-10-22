package com.fiply.leaderboard.internal.port;

import com.fiply.users.Avatar;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface UserDirectoryPort {

    Map<UUID, PlayerProfile> profiles(Collection<UUID> userIds);

    record PlayerProfile(UUID id, String login, Avatar avatar) {
    }
}
