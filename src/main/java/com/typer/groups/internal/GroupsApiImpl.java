package com.typer.groups.internal;

import com.typer.groups.GroupInfo;
import com.typer.groups.GroupWithRuleset;
import com.typer.groups.GroupsApi;
import com.typer.groups.RulesetPoints;
import com.typer.groups.internal.domain.Group;
import com.typer.groups.internal.domain.GroupLeagueRow;
import com.typer.groups.internal.domain.GroupRepository;
import com.typer.groups.internal.domain.PointRuleset;
import com.typer.groups.internal.domain.PointRulesetRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class GroupsApiImpl implements GroupsApi {

    private final GroupRepository groupRepository;
    private final PointRulesetRepository pointRulesetRepository;

    @Override
    public List<GroupInfo> userGroups(UUID userId) {
        List<Group> groups = groupRepository.findGroupsByMember(userId);
        if (groups.isEmpty()) {
            return List.of();
        }
        Map<UUID, List<Long>> leaguesByGroup = groupRepository.findLeaguesByGroupIds(groups.stream().map(Group::getId).toList()).stream()
                .collect(Collectors.groupingBy(GroupLeagueRow::groupId,
                        Collectors.mapping(GroupLeagueRow::leagueApiId, Collectors.toList())));
        Set<UUID> owned = groupRepository.findGroupIdsOwnedBy(userId);
        return groups.stream()
                .map(group -> new GroupInfo(group.getId(), group.getName(),
                        leaguesByGroup.getOrDefault(group.getId(), List.of()),
                        owned.contains(group.getId())))
                .toList();
    }

    @Override
    public List<GroupWithRuleset> groupsForUserAndLeague(UUID userId, long leagueApiId) {
        List<Group> groups = groupRepository.findGroupsByMemberAndLeague(userId, leagueApiId);
        RulesetPoints fallback = groups.stream().anyMatch(group -> group.getRuleset() == null)
                ? defaultRuleset()
                : null;
        return groups.stream()
                .map(group -> new GroupWithRuleset(group.getId(), group.getName(), effectiveRuleset(group, fallback)))
                .toList();
    }

    @Override
    public Set<UUID> groupPeers(UUID userId) {
        return groupRepository.findPeerUserIds(userId);
    }

    @Override
    public Optional<Set<Long>> leaguesTrackedBy(UUID userId, UUID groupId) {
        if (!groupRepository.isMember(groupId, userId)) {
            return Optional.empty();
        }
        return Optional.of(groupRepository.findLeaguesByGroupIds(List.of(groupId)).stream()
                .map(GroupLeagueRow::leagueApiId)
                .collect(Collectors.toUnmodifiableSet()));
    }

    @Override
    public Set<UUID> groupMembers(UUID groupId) {
        return groupRepository.findMemberUserIds(groupId);
    }

    @Override
    public RulesetPoints defaultRuleset() {
        return pointRulesetRepository.findDefault()
                .map(GroupsApiImpl::toRulesetPoints)
                .orElseThrow(() -> new IllegalStateException("No default point ruleset configured"));
    }

    private RulesetPoints effectiveRuleset(Group group, RulesetPoints defaultRuleset) {
        PointRuleset ruleset = group.getRuleset();
        return ruleset == null ? defaultRuleset : toRulesetPoints(ruleset);
    }

    private static RulesetPoints toRulesetPoints(PointRuleset ruleset) {
        return new RulesetPoints(
                ruleset.getExactScorePoints(),
                ruleset.getWinnerPoints(),
                ruleset.getScorerPoints(),
                ruleset.getAssistPoints(),
                ruleset.getCardsPoints(),
                ruleset.getSeasonMarketPoints(),
                ruleset.getOddMultiplier()
        );
    }
}
