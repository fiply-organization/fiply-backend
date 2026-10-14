package com.fiply.leaderboard.internal;

import com.fiply.leaderboard.internal.port.GroupMembershipPort.GroupScope;
import com.fiply.leaderboard.internal.port.PlayerTallyPort;
import com.fiply.shared.game.CompetitionSeason;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class GroupRanking {

    private final PlayerTallyPort tallyPort;

    public Map<UUID, Integer> ranksOf(UUID userId, Map<UUID, GroupScope> scopes) {
        Map<UUID, GroupScope> ranked = new HashMap<>();
        scopes.forEach((groupId, scope) -> {
            if (scope.members().contains(userId) && !scope.seasons().isEmpty()) {
                ranked.put(groupId, scope);
            }
        });
        if (ranked.isEmpty()) {
            return Map.of();
        }
        Set<UUID> members = new HashSet<>();
        Set<CompetitionSeason> seasons = new HashSet<>();
        ranked.values().forEach(scope -> {
            members.addAll(scope.members());
            seasons.addAll(scope.seasons());
        });
        Map<UUID, Map<CompetitionSeason, Long>> points = tallyPort.pointsPerSeason(members, seasons);
        Map<UUID, Integer> ranks = new HashMap<>();
        ranked.forEach((groupId, scope) -> {
            Map<UUID, Long> inGroup = new HashMap<>();
            for (UUID member : scope.members()) {
                Map<CompetitionSeason, Long> perSeason = points.getOrDefault(member, Map.of());
                inGroup.put(member, scope.seasons().stream().distinct()
                        .mapToLong(season -> perSeason.getOrDefault(season, 0L))
                        .sum());
            }
            if (inGroup.values().stream().allMatch(total -> total == 0)) {
                return;
            }
            long mine = inGroup.getOrDefault(userId, 0L);
            long ahead = inGroup.values().stream().filter(total -> total > mine).count();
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
