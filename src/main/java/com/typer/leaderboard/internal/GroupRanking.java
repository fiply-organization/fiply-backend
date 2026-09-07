package com.typer.leaderboard.internal;

import com.typer.leaderboard.internal.port.UserDirectoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class GroupRanking {

    private final LeaderboardStore store;
    private final UserDirectoryPort userDirectoryPort;

    public Map<UUID, Integer> ranksOf(UUID userId, Map<UUID, List<UUID>> membersByGroup) {
        Set<UUID> everyone = membersByGroup.values().stream()
                .flatMap(List::stream)
                .collect(Collectors.toSet());
        if (everyone.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Integer> scores = store.scoresOf(everyone);
        int myPoints = pointsOf(scores, userId);
        Set<UUID> tiedWithMe = everyone.stream()
                .filter(member -> pointsOf(scores, member) == myPoints)
                .collect(Collectors.toSet());
        Comparator<LeaderboardStore.Entry> order = standingOrder(userDirectoryPort.profiles(tiedWithMe));
        LeaderboardStore.Entry me = new LeaderboardStore.Entry(userId, myPoints);
        Map<UUID, Integer> ranks = new HashMap<>();
        membersByGroup.forEach((groupId, members) -> {
            if (!members.contains(userId) || members.stream().allMatch(member -> pointsOf(scores, member) == 0)) {
                return;
            }
            long ahead = members.stream()
                    .filter(member -> !member.equals(userId))
                    .filter(member -> order.compare(entry(member, scores), me) < 0)
                    .count();
            ranks.put(groupId, (int) ahead + 1);
        });
        return Map.copyOf(ranks);
    }

    static Comparator<LeaderboardStore.Entry> standingOrder(Map<UUID, UserDirectoryPort.PlayerProfile> profiles) {
        return Comparator.comparingInt(LeaderboardStore.Entry::points).reversed()
                .thenComparing(entry -> login(profiles, entry.userId()),
                        Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(LeaderboardStore.Entry::userId);
    }

    private static LeaderboardStore.Entry entry(UUID userId, Map<UUID, Integer> scores) {
        return new LeaderboardStore.Entry(userId, pointsOf(scores, userId));
    }

    private static int pointsOf(Map<UUID, Integer> scores, UUID userId) {
        return scores.getOrDefault(userId, 0);
    }

    private static String login(Map<UUID, UserDirectoryPort.PlayerProfile> profiles, UUID userId) {
        UserDirectoryPort.PlayerProfile profile = profiles.get(userId);
        return profile == null ? null : profile.login();
    }
}
