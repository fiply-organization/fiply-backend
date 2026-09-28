package com.typer.leaderboard.internal;

import com.typer.leaderboard.internal.port.CurrentUserPort;
import com.typer.leaderboard.internal.port.FriendsPort;
import com.typer.leaderboard.internal.port.GroupMembershipPort;
import com.typer.leaderboard.internal.port.UserDirectoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class LeaderboardQueryService {

    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 100;

    private final LeaderboardStore store;
    private final UserDirectoryPort userDirectoryPort;
    private final GroupMembershipPort groupMembershipPort;
    private final FriendsPort friendsPort;
    private final CurrentUserPort currentUserPort;

    public Leaderboard standing(LeaderboardScope scope, UUID groupId, Integer limit, String cursor) {
        UUID userId = currentUserPort.currentUserId();
        int offset = offset(cursor);
        int pageSize = pageSize(limit);
        if (groupId != null) {
            if (scope == LeaderboardScope.FRIENDS) {
                throw new ConflictingScopeException();
            }
            return group(userId, groupId, offset, pageSize);
        }
        return scope == LeaderboardScope.FRIENDS
                ? friends(userId, offset, pageSize)
                : global(userId, offset, pageSize);
    }

    private Leaderboard friends(UUID userId, int offset, int pageSize) {
        Set<UUID> circle = new HashSet<>(friendsPort.friendsOf(userId));
        circle.add(userId);
        return standingOf(null, circle, userId, offset, pageSize);
    }

    private Leaderboard global(UUID userId, int offset, int pageSize) {
        List<LeaderboardStore.Entry> page = store.topScores(offset, pageSize);
        long total = store.totalRanked();
        Map<UUID, Integer> previousRanks = new HashMap<>();
        for (LeaderboardStore.Entry entry : page) {
            Integer previous = store.previousPlaceOf(entry.userId());
            if (previous != null) {
                previousRanks.put(entry.userId(), previous);
            }
        }
        Map<UUID, Integer> places = page.isEmpty() ? Map.of()
                : sharedPlaces(page, offset, store.placeFor(page.getFirst().points()));
        Map<UUID, UserDirectoryPort.PlayerProfile> profiles = userDirectoryPort.profiles(
                page.stream().map(LeaderboardStore.Entry::userId).toList());
        List<Leaderboard.Row> rows = toRows(page, profiles, places, previousRanks, userId);
        long next = offset + (long) rows.size();
        return new Leaderboard(null, rows, next < total ? String.valueOf(next) : null);
    }

    private Leaderboard group(UUID userId, UUID groupId, int offset, int pageSize) {
        if (!groupMembershipPort.isMember(userId, groupId)) {
            throw new GroupNotVisibleException(groupId);
        }
        return standingOf(groupId, groupMembershipPort.membersOf(groupId), userId, offset, pageSize);
    }

    private Leaderboard standingOf(UUID groupId, Set<UUID> members, UUID userId, int offset, int pageSize) {
        if (members.isEmpty()) {
            return new Leaderboard(groupId, List.of(), null);
        }
        Map<UUID, Integer> scores = store.scoresOf(members);
        Map<UUID, UserDirectoryPort.PlayerProfile> profiles = userDirectoryPort.profiles(members);
        List<LeaderboardStore.Entry> ordered = members.stream()
                .map(member -> new LeaderboardStore.Entry(member, scores.getOrDefault(member, 0)))
                .sorted(GroupRanking.standingOrder(profiles))
                .toList();

        int from = Math.min(offset, ordered.size());
        int to = (int) Math.min((long) offset + pageSize, ordered.size());
        List<LeaderboardStore.Entry> page = ordered.subList(from, Math.max(from, to));
        Map<UUID, Integer> places = sharedPlaces(ordered, 0, 1);
        List<Leaderboard.Row> rows = toRows(page, profiles, places, previousRanksAmong(members), userId);
        long next = offset + (long) rows.size();
        return new Leaderboard(groupId, rows, next < ordered.size() ? String.valueOf(next) : null);
    }

    private Map<UUID, Integer> previousRanksAmong(Set<UUID> members) {
        Map<UUID, Integer> previousPoints = store.previousScoresOf(members);
        List<LeaderboardStore.Entry> ordered = previousPoints.entrySet().stream()
                .map(entry -> new LeaderboardStore.Entry(entry.getKey(), entry.getValue()))
                .sorted(Comparator.comparingInt(LeaderboardStore.Entry::points).reversed())
                .toList();
        return sharedPlaces(ordered, 0, 1);
    }

    static Map<UUID, Integer> sharedPlaces(List<LeaderboardStore.Entry> orderedFromTheTop, int offset,
                                           int firstPlace) {
        Map<UUID, Integer> places = new HashMap<>();
        int place = firstPlace;
        for (int index = 0; index < orderedFromTheTop.size(); index++) {
            LeaderboardStore.Entry entry = orderedFromTheTop.get(index);
            if (index > 0 && entry.points() < orderedFromTheTop.get(index - 1).points()) {
                place = offset + index + 1;
            }
            places.put(entry.userId(), place);
        }
        return places;
    }

    private List<Leaderboard.Row> toRows(List<LeaderboardStore.Entry> page,
                                         Map<UUID, UserDirectoryPort.PlayerProfile> profiles,
                                         Map<UUID, Integer> places,
                                         Map<UUID, Integer> previousRanks,
                                         UUID userId) {
        List<Leaderboard.Row> rows = new ArrayList<>(page.size());
        for (LeaderboardStore.Entry entry : page) {
            UserDirectoryPort.PlayerProfile profile = profiles.get(entry.userId());
            rows.add(new Leaderboard.Row(
                    entry.userId(),
                    profile == null ? null : profile.login(),
                    profile == null ? null : profile.avatarUrl(),
                    places.get(entry.userId()),
                    previousRanks.get(entry.userId()),
                    entry.points(),
                    entry.userId().equals(userId)));
        }
        return List.copyOf(rows);
    }

    private static int pageSize(Integer limit) {
        if (limit == null || limit <= 0) {
            return DEFAULT_LIMIT;
        }
        return Math.min(limit, MAX_LIMIT);
    }

    private static int offset(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return 0;
        }
        try {
            return Math.max(0, Integer.parseInt(cursor.trim()));
        } catch (NumberFormatException ignored) {
            throw new InvalidCursorException(cursor);
        }
    }
}
