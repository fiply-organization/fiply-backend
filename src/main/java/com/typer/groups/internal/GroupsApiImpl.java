package com.typer.groups.internal;

import com.typer.groups.GroupInfo;
import com.typer.groups.GroupMemberPreview;
import com.typer.groups.GroupRankProvider;
import com.typer.groups.GroupWithRuleset;
import com.typer.groups.GroupsApi;
import com.typer.groups.RulesetPoints;
import com.typer.groups.internal.domain.Group;
import com.typer.groups.internal.domain.GroupLeagueRow;
import com.typer.groups.internal.domain.GroupMemberRow;
import com.typer.groups.internal.domain.GroupRepository;
import com.typer.groups.internal.domain.PointRuleset;
import com.typer.groups.internal.domain.PointRulesetRepository;
import com.typer.groups.internal.port.UserDirectoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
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

    private static final int PREVIEW_SIZE = 3;

    private final GroupRepository groupRepository;
    private final PointRulesetRepository pointRulesetRepository;
    private final UserDirectoryPort userDirectoryPort;
    private final Optional<GroupRankProvider> rankProvider;

    @Override
    public List<GroupInfo> userGroups(UUID userId) {
        List<Group> groups = groupRepository.findGroupsByMember(userId);
        if (groups.isEmpty()) {
            return List.of();
        }
        List<UUID> groupIds = groups.stream().map(Group::getId).toList();
        Map<UUID, List<Long>> leaguesByGroup = groupRepository.findLeaguesByGroupIds(groupIds).stream()
                .collect(Collectors.groupingBy(GroupLeagueRow::groupId,
                        Collectors.mapping(GroupLeagueRow::leagueApiId, Collectors.toList())));
        Set<UUID> owned = groupRepository.findGroupIdsOwnedBy(userId);
        Map<UUID, List<UUID>> membersByGroup = groupRepository.findMembersByGroupIds(groupIds).stream()
                .collect(Collectors.groupingBy(GroupMemberRow::groupId, LinkedHashMap::new,
                        Collectors.mapping(GroupMemberRow::userId, Collectors.toList())));
        Map<UUID, Integer> ranks = rankProvider
                .map(provider -> provider.ranksOf(userId, membersByGroup))
                .orElseGet(Map::of);
        Map<UUID, UserDirectoryPort.PlayerProfile> profiles = userDirectoryPort.profiles(
                membersByGroup.values().stream()
                        .flatMap(members -> members.stream().limit(PREVIEW_SIZE))
                        .distinct()
                        .toList());
        return groups.stream()
                .map(group -> {
                    List<UUID> members = membersByGroup.getOrDefault(group.getId(), List.of());
                    return new GroupInfo(group.getId(), group.getName(),
                            leaguesByGroup.getOrDefault(group.getId(), List.of()),
                            owned.contains(group.getId()),
                            members.size(),
                            preview(members, profiles),
                            ranks.get(group.getId()));
                })
                .toList();
    }

    private static List<GroupMemberPreview> preview(List<UUID> members,
                                                    Map<UUID, UserDirectoryPort.PlayerProfile> profiles) {
        return members.stream()
                .limit(PREVIEW_SIZE)
                .map(member -> {
                    UserDirectoryPort.PlayerProfile profile = profiles.get(member);
                    return new GroupMemberPreview(member,
                            profile == null ? null : profile.login(),
                            profile == null ? null : profile.avatarUrl());
                })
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
    public boolean isMember(UUID userId, UUID groupId) {
        return groupRepository.isMember(groupId, userId);
    }

    @Override
    public RulesetPoints defaultRuleset() {
        return pointRulesetRepository.findDefault()
                .map(PointRuleset::points)
                .orElseThrow(() -> new IllegalStateException("No default point ruleset configured"));
    }

    private RulesetPoints effectiveRuleset(Group group, RulesetPoints defaultRuleset) {
        PointRuleset ruleset = group.getRuleset();
        return ruleset == null ? defaultRuleset : ruleset.points();
    }
}
