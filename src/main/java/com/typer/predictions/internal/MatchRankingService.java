package com.typer.predictions.internal;

import com.typer.groups.RulesetPoints;
import com.typer.predictions.ExactScoreRule;
import com.typer.predictions.internal.domain.UserPointsTotal;
import com.typer.predictions.internal.domain.UserPrediction;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.CurrentUserPort;
import com.typer.predictions.internal.port.FixturePort;
import com.typer.predictions.internal.port.GroupContextPort;
import com.typer.predictions.internal.port.UserDirectoryPort;
import com.typer.shared.game.BetType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.ToLongFunction;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MatchRankingService {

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
        if (!predictionLock.othersCanSee(fixture)) {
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

        Map<UUID, Integer> live = provisionalPoints(fixtureApiId, byUser);

        record Scored(UUID userId, String login, String avatar, int betsPlaced, int points, Integer livePoints) {
            int shown() {
                return livePoints == null ? points : livePoints;
            }
        }
        List<Scored> ordered = byUser.entrySet().stream()
                .map(entry -> {
                    UserDirectoryPort.PlayerProfile profile = profiles.get(entry.getKey());
                    return new Scored(
                            entry.getKey(),
                            profile == null ? null : profile.login(),
                            profile == null ? null : profile.avatarUrl(),
                            entry.getValue().size(),
                            entry.getValue().stream().mapToInt(UserPrediction::getGlobalPoints).sum(),
                            live.get(entry.getKey()));
                })
                .sorted(Comparator.comparingInt(Scored::shown).reversed()
                        .thenComparing(Comparator.comparingInt(Scored::betsPlaced).reversed())
                        .thenComparing(Scored::login, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Scored::userId))
                .toList();

        Map<UUID, MatchRanking.Trend> trends = trendsOf(fixtureApiId, byUser,
                ordered.stream().collect(Collectors.toMap(Scored::userId, Scored::points)));

        int offset = Pagination.offset(cursor);
        int pageSize = Pagination.pageSize(limit);
        List<MatchRanking.Row> rows = new java.util.ArrayList<>();
        for (int index = offset; index < Math.min(offset + pageSize, ordered.size()); index++) {
            Scored scored = ordered.get(index);
            rows.add(new MatchRanking.Row(
                    scored.userId(),
                    scored.login(),
                    scored.avatar(),
                    index + 1,
                    trends.get(scored.userId()),
                    scored.betsPlaced(),
                    MatchBets.TOTAL,
                    scored.points(),
                    scored.livePoints(),
                    scored.userId().equals(userId)));
        }
        int next = offset + rows.size();
        String nextCursor = next < ordered.size() ? String.valueOf(next) : null;
        return new MatchRanking(fixtureApiId, true, List.copyOf(rows), nextCursor);
    }

    private Map<UUID, Integer> provisionalPoints(long fixtureApiId, Map<UUID, List<UserPrediction>> byUser) {
        boolean settled = byUser.values().stream()
                .flatMap(List::stream)
                .anyMatch(prediction -> prediction.getSettledAt() != null);
        if (settled) {
            return Map.of();
        }
        FixturePort.MatchTruth truth = fixturePort.matchTruth(fixtureApiId).orElse(null);
        if (truth == null || truth.goalsHome() == null || truth.goalsAway() == null) {
            return Map.of();
        }
        RulesetPoints ruleset = groupContextPort.defaultRuleset();
        return byUser.entrySet().stream().collect(Collectors.toMap(
                Map.Entry::getKey,
                entry -> entry.getValue().stream()
                        .mapToInt(prediction -> bankedSoFar(prediction, truth, ruleset))
                        .sum()));
    }

    private static int bankedSoFar(UserPrediction prediction, FixturePort.MatchTruth truth, RulesetPoints ruleset) {
        if (prediction.getBetType() != BetType.EXACT_SCORE) {
            return 0;
        }
        return ruleset.pointsFor(BetType.EXACT_SCORE, ExactScoreRule.outcome(
                prediction.getPredictedHomeGoals(),
                prediction.getPredictedAwayGoals(),
                truth.goalsHome(),
                truth.goalsAway()));
    }

    private Map<UUID, MatchRanking.Trend> trendsOf(long fixtureApiId,
                                                   Map<UUID, List<UserPrediction>> byUser,
                                                   Map<UUID, Integer> pointsFromThisMatch) {
        boolean settled = byUser.values().stream()
                .flatMap(List::stream)
                .anyMatch(prediction -> prediction.getSettledAt() != null);
        if (!settled) {
            return Map.of();
        }
        Set<UUID> players = byUser.keySet();
        Map<UUID, Long> totalsNow = repository.sumGlobalPointsByUserIds(players).stream()
                .collect(Collectors.toMap(UserPointsTotal::userId, UserPointsTotal::totalPoints));
        Set<UUID> seenBefore = repository.findUsersSettledOutsideFixture(players, fixtureApiId);

        Map<UUID, Integer> rankNow = ranksBy(players, player -> totalsNow.getOrDefault(player, 0L));
        Map<UUID, Integer> rankBefore = ranksBy(players, player ->
                totalsNow.getOrDefault(player, 0L) - pointsFromThisMatch.getOrDefault(player, 0));

        return players.stream().collect(Collectors.toMap(Function.identity(), player -> {
            if (!seenBefore.contains(player)) {
                return MatchRanking.Trend.NEW;
            }
            int moved = Integer.compare(rankBefore.get(player), rankNow.get(player));
            if (moved > 0) {
                return MatchRanking.Trend.UP;
            }
            return moved < 0 ? MatchRanking.Trend.DOWN : MatchRanking.Trend.SAME;
        }));
    }

    private static Map<UUID, Integer> ranksBy(Set<UUID> players, ToLongFunction<UUID> score) {
        List<UUID> ordered = players.stream()
                .sorted(Comparator.comparingLong(score).reversed().thenComparing(UUID::toString))
                .toList();
        Map<UUID, Integer> ranks = new java.util.HashMap<>();
        for (int index = 0; index < ordered.size(); index++) {
            ranks.put(ordered.get(index), index + 1);
        }
        return ranks;
    }
}
