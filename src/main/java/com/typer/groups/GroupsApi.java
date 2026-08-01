package com.typer.groups;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface GroupsApi {

    List<GroupInfo> userGroups(UUID userId);

    List<GroupWithRuleset> groupsForUserAndLeague(UUID userId, long leagueApiId);

    Set<UUID> groupPeers(UUID userId);

    Set<UUID> groupMembers(UUID groupId);

    RulesetPoints defaultRuleset();
}
