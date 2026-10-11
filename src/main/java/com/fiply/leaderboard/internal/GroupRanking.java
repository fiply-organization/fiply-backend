package com.fiply.leaderboard.internal;

import com.fiply.leaderboard.internal.port.GroupMembershipPort.GroupScope;
import com.fiply.leaderboard.internal.port.PlayerTallyPort;
import com.fiply.leaderboard.internal.port.UserDirectoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class GroupRanking {

    private final PlayerTallyPort tallyPort;

    public Map<UUID, Integer> ranksOf(UUID userId, Map<UUID, GroupScope> scopes) {
        Map<UUID, Integer> ranks = new HashMap<>();
        scopes.forEach((groupId, scope) -> {
            if (!scope.members().contains(userId) || scope.seasons().isEmpty()) {
                return;
            }
            Map<UUID, PlayerTallyPort.Tally> tallies = tallyPort.inSeasons(scope.members(), scope.seasons());
            if (tallies.values().stream().allMatch(tally -> tally.points() == 0)) {
                return;
            }
            long mine = tallies.getOrDefault(userId, PlayerTallyPort.Tally.EMPTY).points();
            long ahead = tallies.values().stream().filter(tally -> tally.points() > mine).count();
            ranks.put(groupId, (int) ahead + 1);
        });
        return Map.copyOf(ranks);
    }

    static Comparator<Standing> standingOrder() {
        return Comparator.comparingLong(Standing::points).reversed()
                .thenComparing(Standing::accuracy, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(Standing::userId);
    }

    record Standing(UUID userId, long points, Double accuracy) {
    }
}
