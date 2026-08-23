package com.typer.leaderboard.internal;

import com.typer.leaderboard.internal.port.CurrentUserPort;
import com.typer.leaderboard.internal.port.GroupMembershipPort;
import com.typer.leaderboard.internal.port.UserDirectoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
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
        return standingOf(null, groupMembershipPort.peersOf(userId), userId, offset, pageSize);
    }

    private Leaderboard global(UUID userId, int offset, int pageSize) {
        List<LeaderboardStore.Entry> page = store.topScores(offset, pageSize);
        long total = store.totalRanked();
        List<Leaderboard.Row> rows = toRows(page, userId, offset);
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
                .sorted(Comparator.comparingInt(LeaderboardStore.Entry::points).reversed()
                        .thenComparing(entry -> login(profiles, entry.userId()),
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(LeaderboardStore.Entry::userId))
                .toList();

        int from = Math.min(offset, ordered.size());
        int to = (int) Math.min((long) offset + pageSize, ordered.size());
        List<LeaderboardStore.Entry> page = ordered.subList(from, Math.max(from, to));
        List<Leaderboard.Row> rows = toRows(page, profiles, userId, offset);
        long next = offset + (long) rows.size();
        return new Leaderboard(groupId, rows, next < ordered.size() ? String.valueOf(next) : null);
    }

    private List<Leaderboard.Row> toRows(List<LeaderboardStore.Entry> page, UUID userId, int offset) {
        Map<UUID, UserDirectoryPort.PlayerProfile> profiles = userDirectoryPort.profiles(
                page.stream().map(LeaderboardStore.Entry::userId).toList());
        return toRows(page, profiles, userId, offset);
    }

    private List<Leaderboard.Row> toRows(List<LeaderboardStore.Entry> page,
                                         Map<UUID, UserDirectoryPort.PlayerProfile> profiles,
                                         UUID userId,
                                         int offset) {
        List<Leaderboard.Row> rows = new ArrayList<>(page.size());
        for (int index = 0; index < page.size(); index++) {
            LeaderboardStore.Entry entry = page.get(index);
            UserDirectoryPort.PlayerProfile profile = profiles.get(entry.userId());
            rows.add(new Leaderboard.Row(
                    entry.userId(),
                    profile == null ? null : profile.login(),
                    profile == null ? null : profile.avatarUrl(),
                    offset + index + 1,
                    entry.points(),
                    entry.userId().equals(userId)));
        }
        return List.copyOf(rows);
    }

    private static String login(Map<UUID, UserDirectoryPort.PlayerProfile> profiles, UUID userId) {
        UserDirectoryPort.PlayerProfile profile = profiles.get(userId);
        return profile == null ? null : profile.login();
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
