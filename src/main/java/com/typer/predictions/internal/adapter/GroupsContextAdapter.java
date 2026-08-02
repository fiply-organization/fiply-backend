package com.typer.predictions.internal.adapter;

import com.typer.groups.GroupsApi;
import com.typer.predictions.internal.port.GroupContextPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class GroupsContextAdapter implements GroupContextPort {

    private final GroupsApi groupsApi;

    @Override
    public List<GroupRef> groupsForFixture(UUID userId, long leagueApiId) {
        return groupsApi.groupsForUserAndLeague(userId, leagueApiId).stream()
                .map(group -> new GroupRef(group.id(), group.name()))
                .toList();
    }

    @Override
    public List<ScoringGroup> scoringGroups(UUID userId, long leagueApiId) {
        return groupsApi.groupsForUserAndLeague(userId, leagueApiId).stream()
                .map(group -> new ScoringGroup(group.id(), group.name(), group.ruleset()))
                .toList();
    }

    @Override
    public Set<UUID> groupPeers(UUID userId) {
        return groupsApi.groupPeers(userId);
    }

    @Override
    public int defaultSeasonMarketPoints() {
        return groupsApi.defaultRuleset().seasonMarket();
    }

    @Override
    public Set<Long> leaguesTrackedByGroup(UUID userId, UUID groupId) {
        return groupsApi.userGroups(userId).stream()
                .filter(group -> group.id().equals(groupId))
                .findFirst()
                .map(group -> Set.copyOf(group.leagueApiIds()))
                .orElseGet(Set::of);
    }
}
