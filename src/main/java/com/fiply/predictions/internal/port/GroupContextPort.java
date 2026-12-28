package com.fiply.predictions.internal.port;

import com.fiply.groups.RulesetPoints;
import com.fiply.shared.game.CompetitionSeason;
import com.fiply.shared.game.SeasonMarketType;

import org.jspecify.annotations.Nullable;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface GroupContextPort {

    List<GroupRef> groupsForFixture(UUID userId, long leagueApiId);

    Optional<Set<Long>> leaguesTrackedByGroup(UUID userId, UUID groupId);

    Set<Long> leaguesTrackedByAnyGroup(UUID userId);

    Optional<Set<CompetitionSeason>> seasonsTrackedByGroup(UUID userId, UUID groupId);

    Set<UUID> groupPeers(UUID userId);

    boolean isMember(UUID userId, UUID groupId);

    int seasonMarketPoints(SeasonMarketType type, boolean decidedByFinal);

    RulesetPoints defaultRuleset();

    GroupActivity activityAmong(Collection<UUID> userIds);

    record GroupActivity(Set<UUID> members, Set<UUID> inviters, @Nullable OffsetDateTime invitersCountedFrom) {
    }

    record GroupRef(UUID id, String name) {
    }
}
