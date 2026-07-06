package com.typer.groups;

import java.util.List;
import java.util.UUID;

public interface GroupsApi {

    List<GroupInfo> userGroups(UUID userId);

    List<GroupWithRuleset> groupsForUserAndLeague(UUID userId, long leagueApiId);

    RulesetPoints defaultRuleset();
}
