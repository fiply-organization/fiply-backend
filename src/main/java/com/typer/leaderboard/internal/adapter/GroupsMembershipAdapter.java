package com.typer.leaderboard.internal.adapter;

import com.typer.groups.GroupsApi;
import com.typer.leaderboard.internal.port.GroupMembershipPort;
import com.typer.shared.game.CompetitionSeason;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class GroupsMembershipAdapter implements GroupMembershipPort {

    private final GroupsApi groupsApi;

    @Override
    public Optional<GroupScope> standingScope(UUID userId, UUID groupId, CompetitionSeason season) {
        return groupsApi.standingScope(userId, groupId, season)
                .map(scope -> new GroupScope(scope.members(), scope.seasons(), scope.finished()));
    }
}
