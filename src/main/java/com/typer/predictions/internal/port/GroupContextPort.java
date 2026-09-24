package com.typer.predictions.internal.port;

import com.typer.groups.RulesetPoints;
import com.typer.shared.game.SeasonMarketType;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface GroupContextPort {

    List<GroupRef> groupsForFixture(UUID userId, long leagueApiId);

    List<ScoringGroup> scoringGroups(UUID userId, long leagueApiId);

    Optional<Set<Long>> leaguesTrackedByGroup(UUID userId, UUID groupId);

    Set<UUID> groupPeers(UUID userId);

    int seasonMarketPoints(SeasonMarketType type, boolean decidedByFinal);

    RulesetPoints defaultRuleset();

    record GroupRef(UUID id, String name) {
    }

    record ScoringGroup(UUID id, String name, RulesetPoints ruleset) {
    }
}
