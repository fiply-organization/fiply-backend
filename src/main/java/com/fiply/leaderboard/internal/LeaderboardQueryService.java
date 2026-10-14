package com.fiply.leaderboard.internal;

import com.fiply.leaderboard.internal.GroupRanking.Standing;
import com.fiply.leaderboard.internal.port.CurrentUserPort;
import com.fiply.leaderboard.internal.port.GroupMembershipPort;
import com.fiply.leaderboard.internal.port.GroupMembershipPort.GroupScope;
import com.fiply.leaderboard.internal.port.PlayerTallyPort;
import com.fiply.leaderboard.internal.port.UserDirectoryPort;
import com.fiply.shared.game.CompetitionSeason;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class LeaderboardQueryService {

    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 100;

    private final MovementSnapshot snapshot;
    private final UserDirectoryPort userDirectoryPort;
    private final GroupMembershipPort groupMembershipPort;
    private final PlayerTallyPort tallyPort;
    private final CurrentUserPort currentUserPort;

    public Leaderboard standing(UUID groupId, Long leagueApiId, Integer seasonYear, LadderAround around,
                                Integer limit, String cursor) {
        UUID userId = currentUserPort.currentUserId();
        Window window = Window.of(cursor, cursor == null && around == LadderAround.ME);
        int pageSize = pageSize(limit);
        if ((leagueApiId == null) != (seasonYear == null)) {
            throw new InvalidSeasonFilterException();
        }
        CompetitionSeason season = leagueApiId == null ? null : new CompetitionSeason(leagueApiId, seasonYear);
        return group(userId, groupId, season, window, pageSize);
    }

    private Leaderboard group(UUID userId, UUID groupId, CompetitionSeason season, Window window, int pageSize) {
        GroupScope scope = groupMembershipPort.standingScope(userId, groupId, season)
                .orElseThrow(() -> new GroupNotVisibleException(groupId));
        if (season != null && scope.seasons().isEmpty()) {
            throw new SeasonNotTrackedException(groupId, season);
        }
        Map<UUID, PlayerTallyPort.Tally> tallies = tallyPort.inSeasons(scope.members(), scope.seasons());
        Map<UUID, Long> points = new HashMap<>();
        tallies.forEach((member, tally) -> points.put(member, tally.points()));
        Map<UUID, Integer> previousRanks = scope.finished() ? Map.of() : previousGroupRanks(scope);
        Page page = standingOf(scope.members(), points, accuracyOf(tallies), previousRanks, userId, window, pageSize);
        return new Leaderboard(groupId,
                season == null ? null : season.leagueApiId(),
                season == null ? null : season.seasonYear(),
                scope.finished(), page.rows(), page.nextCursor(), page.previousCursor());
    }

    private Map<UUID, Integer> previousGroupRanks(GroupScope scope) {
        Optional<Instant> snapshotAt = snapshot.takenAt();
        if (snapshotAt.isEmpty() || scope.seasons().isEmpty()) {
            return Map.of();
        }
        Map<UUID, PlayerTallyPort.Tally> before =
                tallyPort.inSeasonsSettledBefore(scope.members(), scope.seasons(), snapshotAt.get());
        return placesByPoints(scope.members().stream().map(member -> new Standing(member,
                before.getOrDefault(member, PlayerTallyPort.Tally.EMPTY).points(), null)));
    }

    private Page standingOf(Set<UUID> members, Map<UUID, Long> points, Map<UUID, Double> accuracy,
                            Map<UUID, Integer> previousRanks, UUID userId, Window window, int pageSize) {
        if (members.isEmpty()) {
            return new Page(List.of(), null, null);
        }
        List<Standing> ordered = members.stream()
                .map(member -> new Standing(member, points.getOrDefault(member, 0L), accuracy.get(member)))
                .sorted(GroupRanking.standingOrder())
                .toList();
        Slice slice = window.start(ordered.size(), pageSize, () -> indexOf(ordered, userId));
        int offset = slice.offset();
        int from = Math.min(offset, ordered.size());
        int to = (int) Math.min((long) offset + slice.size(), ordered.size());
        Map<UUID, Integer> places = sharedPlaces(ordered, 0, 1);
        List<Standing> page = ordered.subList(from, Math.max(from, to));
        Map<UUID, UserDirectoryPort.PlayerProfile> profiles = userDirectoryPort.profiles(
                page.stream().map(Standing::userId).toList());
        List<Leaderboard.Row> rows = page.stream()
                .map(standing -> row(standing.userId(), (int) standing.points(), standing.accuracy(), places,
                        previousRanks, profiles, userId))
                .toList();
        long next = offset + (long) rows.size();
        return new Page(rows, next < ordered.size() ? String.valueOf(next) : null, Window.previousOf(offset));
    }

    private static Long indexOf(List<Standing> ordered, UUID userId) {
        for (int index = 0; index < ordered.size(); index++) {
            if (ordered.get(index).userId().equals(userId)) {
                return (long) index;
            }
        }
        return null;
    }

    private static Map<UUID, Integer> placesByPoints(Stream<Standing> standings) {
        return sharedPlaces(standings.sorted(Comparator.comparingLong(Standing::points).reversed()).toList(), 0, 1);
    }

    static Map<UUID, Integer> sharedPlaces(List<Standing> orderedFromTheTop, int offset, int firstPlace) {
        Map<UUID, Integer> places = new HashMap<>();
        int place = firstPlace;
        for (int index = 0; index < orderedFromTheTop.size(); index++) {
            Standing standing = orderedFromTheTop.get(index);
            if (index > 0 && standing.points() < orderedFromTheTop.get(index - 1).points()) {
                place = offset + index + 1;
            }
            places.put(standing.userId(), place);
        }
        return places;
    }

    private static Leaderboard.Row row(UUID member, int points, Double accuracy, Map<UUID, Integer> places,
                                       Map<UUID, Integer> previousRanks,
                                       Map<UUID, UserDirectoryPort.PlayerProfile> profiles, UUID userId) {
        UserDirectoryPort.PlayerProfile profile = profiles.get(member);
        return new Leaderboard.Row(
                member,
                profile == null ? null : profile.login(),
                profile == null ? null : profile.avatarUrl(),
                places.get(member),
                previousRanks.get(member),
                points,
                accuracy,
                member.equals(userId));
    }

    private static Map<UUID, Double> accuracyOf(Map<UUID, PlayerTallyPort.Tally> tallies) {
        Map<UUID, Double> accuracy = new HashMap<>();
        tallies.forEach((member, tally) -> {
            Double value = tally.accuracy();
            if (value != null) {
                accuracy.put(member, value);
            }
        });
        return accuracy;
    }

    static int pageSize(Integer limit) {
        if (limit == null || limit <= 0) {
            return DEFAULT_LIMIT;
        }
        return Math.min(limit, MAX_LIMIT);
    }

    private record Page(List<Leaderboard.Row> rows, String nextCursor, String previousCursor) {
    }

    record Slice(int offset, int size) {
    }

    record Window(Integer from, Integer endingAt, boolean aroundMe) {

        static Window of(String cursor, boolean aroundMe) {
            if (cursor == null || cursor.isBlank()) {
                return new Window(0, null, aroundMe);
            }
            String trimmed = cursor.trim();
            try {
                if (trimmed.startsWith("-")) {
                    return new Window(null, Math.max(0, Integer.parseInt(trimmed.substring(1))), false);
                }
                return new Window(Math.max(0, Integer.parseInt(trimmed)), null, false);
            } catch (NumberFormatException ignored) {
                throw new InvalidCursorException(cursor);
            }
        }

        static String previousOf(int offset) {
            return offset > 0 ? "-" + offset : null;
        }

        Slice start(long total, int pageSize, Supplier<Long> myIndex) {
            if (endingAt != null) {
                int end = (int) Math.min(endingAt, total);
                int begin = Math.max(0, end - pageSize);
                return new Slice(begin, end - begin);
            }
            if (aroundMe) {
                Long index = myIndex.get();
                if (index != null) {
                    long begin = Math.max(0, Math.min(index - pageSize / 2, total - pageSize));
                    return new Slice((int) begin, pageSize);
                }
            }
            return new Slice(from, pageSize);
        }
    }
}
