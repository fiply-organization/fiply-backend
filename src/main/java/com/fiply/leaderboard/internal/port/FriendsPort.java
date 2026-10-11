package com.fiply.leaderboard.internal.port;

import java.util.Set;
import java.util.UUID;

public interface FriendsPort {

    Set<UUID> friendsOf(UUID userId);
}
