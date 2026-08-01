package com.typer.predictions.internal;

import com.typer.predictions.internal.domain.UserPrediction;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.CurrentUserPort;
import com.typer.predictions.internal.port.FixturePort;
import com.typer.predictions.internal.port.GroupContextPort;
import com.typer.predictions.internal.port.UserDirectoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MatchRankingService {

    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 100;

    private final UserPredictionRepository repository;
    private final FixturePort fixturePort;
    private final GroupContextPort groupContextPort;
    private final CurrentUserPort currentUserPort;
    private final UserDirectoryPort userDirectoryPort;
    private final PredictionLock predictionLock;

    @Transactional(readOnly = true)
    public MatchRanking ranking(long fixtureApiId, Integer limit, String cursor) {
        FixturePort.FixtureView fixture = fixturePort.find(fixtureApiId)
                .orElseThrow(() -> new FixtureNotFoundException(fixtureApiId));
        if (!predictionLock.isLocked(fixture)) {
            return new MatchRanking(fixtureApiId, false, List.of(), null);
        }
        UUID userId = currentUserPort.currentUserId();
        if (repository.findByUserIdAndFixtureApiId(userId, fixtureApiId).isEmpty()) {
            return new MatchRanking(fixtureApiId, true, List.of(), null);
        }

        Set<UUID> peers = groupContextPort.groupPeers(userId);
        if (peers.isEmpty()) {
            return new MatchRanking(fixtureApiId, true, List.of(), null);
        }
        Map<UUID, List<UserPrediction>> byUser = repository.findByFixtureApiIdAndUserIdIn(fixtureApiId, peers).stream()
                .collect(Collectors.groupingBy(UserPrediction::getUserId));
        if (byUser.isEmpty()) {
            return new MatchRanking(fixtureApiId, true, List.of(), null);
        }
        Map<UUID, UserDirectoryPort.PlayerProfile> profiles = userDirectoryPort.profiles(byUser.keySet());

        record Scored(UUID userId, String login, String avatar, int betsPlaced, int points) {
        }
        List<Scored> ordered = byUser.entrySet().stream()
                .map(entry -> {
                    UserDirectoryPort.PlayerProfile profile = profiles.get(entry.getKey());
                    return new Scored(
                            entry.getKey(),
                            profile == null ? null : profile.login(),
                            profile == null ? null : profile.avatarUrl(),
                            entry.getValue().size(),
                            entry.getValue().stream().mapToInt(UserPrediction::getGlobalPoints).sum());
                })
                .sorted(Comparator.comparingInt(Scored::points).reversed()
                        .thenComparing(Comparator.comparingInt(Scored::betsPlaced).reversed())
                        .thenComparing(Scored::login, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Scored::userId))
                .toList();

        int offset = offset(cursor);
        int pageSize = pageSize(limit);
        List<MatchRanking.Row> rows = new java.util.ArrayList<>();
        for (int index = offset; index < Math.min(offset + pageSize, ordered.size()); index++) {
            Scored scored = ordered.get(index);
            rows.add(new MatchRanking.Row(
                    scored.userId(),
                    scored.login(),
                    scored.avatar(),
                    index + 1,
                    null,
                    scored.betsPlaced(),
                    MatchBets.TOTAL,
                    scored.points(),
                    scored.userId().equals(userId)));
        }
        int next = offset + rows.size();
        String nextCursor = next < ordered.size() ? String.valueOf(next) : null;
        return new MatchRanking(fixtureApiId, true, List.copyOf(rows), nextCursor);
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
