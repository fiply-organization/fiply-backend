package com.typer.leaderboard.internal.adapter;

import com.typer.groups.GroupInfo;
import com.typer.groups.GroupsApi;
import com.typer.leaderboard.internal.port.GroupMembershipPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class GroupsMembershipAdapter implements GroupMembershipPort {

    private final GroupsApi groupsApi;

    @Override
    public boolean isMember(UUID userId, UUID groupId) {
        return groupsApi.userGroups(userId).stream()
                .map(GroupInfo::id)
                .anyMatch(groupId::equals);
    }

    @Override
    public Set<UUID> membersOf(UUID groupId) {
        return groupsApi.groupMembers(groupId);
    }

    @Override
    public Set<UUID> peersOf(UUID userId) {
        return groupsApi.groupPeers(userId);
    }
}
