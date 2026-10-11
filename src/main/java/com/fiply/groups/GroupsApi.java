package com.fiply.groups;

import com.fiply.shared.game.CompetitionSeason;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface GroupsApi {

    List<GroupInfo> userGroups(UUID userId);

    List<GroupRef> groupsForUserAndLeague(UUID userId, long leagueApiId);

    Set<UUID> groupPeers(UUID userId);

    Set<UUID> groupMembers(UUID groupId);

    boolean isMember(UUID userId, UUID groupId);

    Optional<Set<Long>> leaguesTrackedBy(UUID userId, UUID groupId);

    Set<Long> leaguesTrackedByAnyGroupOf(UUID userId);

    Optional<GroupStandingScope> standingScope(UUID userId, UUID groupId, CompetitionSeason season);

    RulesetPoints defaultRuleset();
}
