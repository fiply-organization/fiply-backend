package com.fiply.leaderboard.internal.port;

import com.fiply.shared.game.CompetitionSeason;
import com.fiply.shared.game.CountedSeason;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface GroupMembershipPort {

    Optional<GroupScope> standingScope(UUID userId, UUID groupId, CompetitionSeason season);

    record GroupScope(Set<UUID> members, List<CountedSeason> seasons, boolean finished) {
    }
}
