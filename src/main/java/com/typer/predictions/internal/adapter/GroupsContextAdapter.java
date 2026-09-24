package com.typer.predictions.internal.adapter;

import com.typer.groups.GroupsApi;
import com.typer.groups.RulesetPoints;
import com.typer.groups.SeasonMarketScoring;
import com.typer.predictions.internal.port.GroupContextPort;
import com.typer.shared.game.SeasonMarketType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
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
    public int seasonMarketPoints(SeasonMarketType type, boolean decidedByFinal) {
        return SeasonMarketScoring.pointsFor(type, decidedByFinal);
    }

    @Override
    public RulesetPoints defaultRuleset() {
        return groupsApi.defaultRuleset();
    }

    @Override
    public Optional<Set<Long>> leaguesTrackedByGroup(UUID userId, UUID groupId) {
        return groupsApi.leaguesTrackedBy(userId, groupId);
    }
}
