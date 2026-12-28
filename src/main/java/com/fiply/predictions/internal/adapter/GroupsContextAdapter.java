package com.fiply.predictions.internal.adapter;

import com.fiply.groups.GroupActivation;
import com.fiply.groups.GroupsApi;
import com.fiply.groups.RulesetPoints;
import com.fiply.groups.SeasonMarketScoring;
import com.fiply.predictions.internal.port.GroupContextPort;
import com.fiply.shared.game.CompetitionSeason;
import com.fiply.shared.game.SeasonMarketType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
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
    public Set<UUID> groupPeers(UUID userId) {
        return groupsApi.groupPeers(userId);
    }

    @Override
    public boolean isMember(UUID userId, UUID groupId) {
        return groupsApi.isMember(userId, groupId);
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
    public Optional<Set<CompetitionSeason>> seasonsTrackedByGroup(UUID userId, UUID groupId) {
        return groupsApi.seasonsTrackedBy(userId, groupId);
    }

    @Override
    public Optional<Set<Long>> leaguesTrackedByGroup(UUID userId, UUID groupId) {
        return groupsApi.leaguesTrackedBy(userId, groupId);
    }

    @Override
    public Set<Long> leaguesTrackedByAnyGroup(UUID userId) {
        return groupsApi.leaguesTrackedByAnyGroupOf(userId);
    }

    @Override
    public GroupActivity activityAmong(Collection<UUID> userIds) {
        GroupActivation activation = groupsApi.activationAmong(userIds);
        return new GroupActivity(activation.members(), activation.inviters(), activation.invitersCountedFrom());
    }
}
