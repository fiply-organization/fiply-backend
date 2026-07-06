package com.typer.predictions.internal.port;

import com.typer.groups.RulesetPoints;

import java.util.List;
import java.util.UUID;

public interface GroupContextPort {

    List<GroupRef> groupsForFixture(UUID userId, long leagueApiId);

    List<ScoringGroup> scoringGroups(UUID userId, long leagueApiId);

    record GroupRef(UUID id, String name) {
    }

    record ScoringGroup(UUID id, String name, RulesetPoints ruleset) {
    }
}
