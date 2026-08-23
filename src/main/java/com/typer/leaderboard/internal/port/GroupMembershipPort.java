package com.typer.leaderboard.internal.port;

import java.util.Set;
import java.util.UUID;

public interface GroupMembershipPort {

    boolean isMember(UUID userId, UUID groupId);

    Set<UUID> membersOf(UUID groupId);

    Set<UUID> peersOf(UUID userId);
}
