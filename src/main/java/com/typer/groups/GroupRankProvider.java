package com.typer.groups;

import java.util.Map;
import java.util.UUID;

public interface GroupRankProvider {

    Map<UUID, Integer> ranksOf(UUID userId, Map<UUID, GroupStandingScope> scopes);
}
