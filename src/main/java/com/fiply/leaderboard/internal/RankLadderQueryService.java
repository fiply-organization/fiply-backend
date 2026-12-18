package com.fiply.leaderboard.internal;

import com.fiply.leaderboard.internal.port.CurrentUserPort;
import com.fiply.leaderboard.internal.port.FriendsPort;
import com.fiply.leaderboard.internal.port.RankLadderPort;
import com.fiply.leaderboard.internal.port.RankLadderPort.Slice;
import com.fiply.leaderboard.internal.port.RankLadderPort.Spot;
import com.fiply.leaderboard.internal.port.UserDirectoryPort;
import com.fiply.leaderboard.internal.port.UserDirectoryPort.PlayerProfile;
import com.fiply.ranks.RankFamily;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RankLadderQueryService {

    private static final String FOOTBALL = "football";
    private static final String BEFORE = "-";

    private final RankLadderPort ladderPort;
    private final FriendsPort friendsPort;
    private final UserDirectoryPort userDirectoryPort;
    private final CurrentUserPort currentUserPort;

    public RankLadder ladder(String sport, LeaderboardScope scope, RankFamily family, LadderAround around,
                             Integer limit, String cursor) {
        String normalized = sport == null ? "" : sport.trim().toLowerCase(Locale.ROOT);
        if (!FOOTBALL.equals(normalized)) {
            throw new UnknownLadderSportException(sport);
        }
        UUID userId = currentUserPort.currentUserId();
        Window window = window(cursor, LeaderboardQueryService.pageSize(limit), around == LadderAround.ME);
        Set<UUID> circle = null;
        Set<UUID> hidden = Set.of();
        if (scope == LeaderboardScope.FRIENDS) {
            circle = new HashSet<>(friendsPort.friendsOf(userId));
            circle.add(userId);
        } else {
            hidden = userDirectoryPort.demoPlayerIds();
        }
        Slice slice = ladderPort.slice(normalized, circle, hidden, family, userId, window.start(), window.size());
        Map<UUID, PlayerProfile> profiles = userDirectoryPort.profiles(slice.spots().stream()
                .map(Spot::userId).toList());
        List<RankLadder.Row> rows = slice.spots().stream()
                .map(spot -> row(spot, profiles.get(spot.userId()), userId))
                .toList();
        int end = slice.start() + rows.size();
        return new RankLadder(normalized, slice.seasonKey(), slice.total(), rows,
                slice.start() > 0 ? BEFORE + slice.start() : null,
                end < slice.total() ? String.valueOf(end) : null);
    }

    private static RankLadder.Row row(Spot spot, PlayerProfile profile, UUID userId) {
        return new RankLadder.Row(
                spot.userId(),
                profile == null ? null : profile.login(),
                profile == null ? null : profile.avatar(),
                spot.tier(),
                new RankLadder.Progress(spot.progress(), spot.progressTarget()),
                spot.eliteScore(),
                spot.accuracy(),
                spot.position(),
                spot.placeInTier(),
                null,
                spot.userId().equals(userId));
    }

    static Window window(String cursor, int size, boolean aroundMe) {
        if (cursor == null || cursor.isBlank()) {
            return new Window(aroundMe ? null : 0, size);
        }
        String value = cursor.trim();
        try {
            if (value.startsWith(BEFORE)) {
                int end = Integer.parseInt(value.substring(BEFORE.length()));
                if (end <= 0) {
                    throw new InvalidCursorException(cursor);
                }
                int start = Math.max(0, end - size);
                return new Window(start, end - start);
            }
            int start = Integer.parseInt(value);
            if (start < 0) {
                throw new InvalidCursorException(cursor);
            }
            return new Window(start, size);
        } catch (NumberFormatException ignored) {
            throw new InvalidCursorException(cursor);
        }
    }

    record Window(Integer start, int size) {
    }
}
