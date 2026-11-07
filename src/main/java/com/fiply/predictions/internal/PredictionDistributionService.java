package com.fiply.predictions.internal;

import com.fiply.predictions.internal.domain.PickCounts;
import com.fiply.predictions.internal.domain.UserPrediction;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.predictions.internal.port.CurrentUserPort;
import com.fiply.predictions.internal.port.FixturePort;
import com.fiply.shared.game.BetType;
import com.fiply.shared.game.CardsBucket;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PredictionDistributionService {

    private static final int TOP_OPTIONS = 3;

    private final UserPredictionRepository repository;
    private final FixturePort fixturePort;
    private final PredictionLock predictionLock;
    private final CurrentUserPort currentUserPort;
    private final DemoPlayers demoPlayers;

    @Transactional(readOnly = true)
    public PredictionDistribution distribution(long fixtureApiId, UUID groupId) {
        FixturePort.FixtureView fixture = fixturePort.find(fixtureApiId)
                .orElseThrow(() -> new FixtureNotFoundException(fixtureApiId));
        if (!predictionLock.othersCanSee(fixture)) {
            return new PredictionDistribution(fixtureApiId, false, List.of());
        }
        FixturePort.MatchTruth truth = fixturePort.matchTruth(fixtureApiId).orElse(null);
        Map<BetType, UserPrediction> mine = myBets(fixtureApiId);

        List<PredictionDistribution.MarketDistribution> markets = new ArrayList<>();
        addMarket(markets, exactScoreMarket(fixtureApiId, truth, mine.get(BetType.EXACT_SCORE)));
        addMarket(markets, playerMarket(fixtureApiId, BetType.SCORER, scorers(truth), mine.get(BetType.SCORER)));
        addMarket(markets, playerMarket(fixtureApiId, BetType.ASSIST, assists(truth), mine.get(BetType.ASSIST)));
        addMarket(markets, cardsMarket(fixtureApiId, truth, mine.get(BetType.CARDS)));
        return new PredictionDistribution(fixtureApiId, true, List.copyOf(markets));
    }

    private Map<BetType, UserPrediction> myBets(long fixtureApiId) {
        Map<BetType, UserPrediction> mine = new EnumMap<>(BetType.class);
        repository.findByUserIdAndFixtureApiId(currentUserPort.currentUserId(), fixtureApiId)
                .forEach(bet -> mine.put(bet.getBetType(), bet));
        return mine;
    }

    private void addMarket(List<PredictionDistribution.MarketDistribution> markets,
                           Optional<PredictionDistribution.MarketDistribution> market) {
        market.ifPresent(markets::add);
    }

    private Optional<PredictionDistribution.MarketDistribution> exactScoreMarket(long fixtureApiId,
                                                                                FixturePort.MatchTruth truth,
                                                                                UserPrediction mine) {
        List<PickCounts.ExactScore> counts = repository.countExactScorePicks(fixtureApiId, demoPlayers.leftOutOfCounts());
        long total = counts.stream().mapToLong(PickCounts.ExactScore::total).sum();
        if (total == 0) {
            return Optional.empty();
        }
        List<PickCounts.ExactScore> listed = new ArrayList<>(counts.stream().limit(TOP_OPTIONS).toList());
        if (truth != null) {
            appendScore(listed, counts, truth.goalsHome(), truth.goalsAway());
        }
        if (mine != null) {
            appendScore(listed, counts, mine.getPredictedHomeGoals(), mine.getPredictedAwayGoals());
        }
        List<PredictionDistribution.MarketOption> options = listed.stream()
                .map(count -> new PredictionDistribution.MarketOption(
                        count.homeGoals(),
                        count.awayGoals(),
                        null,
                        null,
                        count.total(),
                        percent(count.total(), total),
                        scoreIsLive(truth, count),
                        mine != null && sameScore(count, mine.getPredictedHomeGoals(), mine.getPredictedAwayGoals())))
                .toList();
        return Optional.of(new PredictionDistribution.MarketDistribution(BetType.EXACT_SCORE, total, options));
    }

    private Optional<PredictionDistribution.MarketDistribution> playerMarket(long fixtureApiId, BetType type,
                                                                            Set<Long> livePlayerApiIds,
                                                                            UserPrediction mine) {
        List<PickCounts.Player> counts = repository.countPlayerPicks(fixtureApiId, type, demoPlayers.leftOutOfCounts());
        long total = counts.stream().mapToLong(PickCounts.Player::total).sum();
        if (total == 0) {
            return Optional.empty();
        }
        List<PickCounts.Player> listed = new ArrayList<>(counts.stream().limit(TOP_OPTIONS).toList());
        livePlayerApiIds.forEach(playerApiId -> appendPlayer(listed, counts, playerApiId));
        if (mine != null) {
            appendPlayer(listed, counts, mine.getPredictedPlayerApiId());
        }
        Map<Long, String> names = fixturePort.playerNames(fixtureApiId, listed.stream()
                .map(PickCounts.Player::playerApiId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        List<PredictionDistribution.MarketOption> options = listed.stream()
                .map(count -> new PredictionDistribution.MarketOption(
                        null,
                        null,
                        new PredictionDistribution.PlayerRef(count.playerApiId(), names.get(count.playerApiId())),
                        null,
                        count.total(),
                        percent(count.total(), total),
                        livePlayerApiIds.contains(count.playerApiId()),
                        mine != null && Objects.equals(count.playerApiId(), mine.getPredictedPlayerApiId())))
                .toList();
        return Optional.of(new PredictionDistribution.MarketDistribution(type, total, options));
    }

    private Optional<PredictionDistribution.MarketDistribution> cardsMarket(long fixtureApiId,
                                                                           FixturePort.MatchTruth truth,
                                                                           UserPrediction mine) {
        List<PickCounts.Cards> counts = repository.countCardsPicks(fixtureApiId, demoPlayers.leftOutOfCounts());
        long total = counts.stream().mapToLong(PickCounts.Cards::total).sum();
        if (total == 0) {
            return Optional.empty();
        }
        List<PickCounts.Cards> listed = new ArrayList<>(counts.stream().limit(TOP_OPTIONS).toList());
        if (truth != null) {
            appendBucket(listed, counts, truth.cardsBucket());
        }
        if (mine != null) {
            appendBucket(listed, counts, mine.getPredictedCardsBucket());
        }
        List<PredictionDistribution.MarketOption> options = listed.stream()
                .map(count -> new PredictionDistribution.MarketOption(
                        null,
                        null,
                        null,
                        count.bucket(),
                        count.total(),
                        percent(count.total(), total),
                        truth != null && count.bucket() == truth.cardsBucket(),
                        mine != null && count.bucket() == mine.getPredictedCardsBucket()))
                .toList();
        return Optional.of(new PredictionDistribution.MarketDistribution(BetType.CARDS, total, options));
    }

    private static void appendScore(List<PickCounts.ExactScore> listed, List<PickCounts.ExactScore> counts,
                                    Integer homeGoals, Integer awayGoals) {
        if (homeGoals == null || awayGoals == null
                || listed.stream().anyMatch(row -> sameScore(row, homeGoals, awayGoals))) {
            return;
        }
        listed.add(counts.stream()
                .filter(row -> sameScore(row, homeGoals, awayGoals))
                .findFirst()
                .orElseGet(() -> new PickCounts.ExactScore(homeGoals, awayGoals, 0L)));
    }

    private static void appendPlayer(List<PickCounts.Player> listed, List<PickCounts.Player> counts,
                                     Long playerApiId) {
        if (playerApiId == null
                || listed.stream().anyMatch(row -> Objects.equals(row.playerApiId(), playerApiId))) {
            return;
        }
        listed.add(counts.stream()
                .filter(row -> Objects.equals(row.playerApiId(), playerApiId))
                .findFirst()
                .orElseGet(() -> new PickCounts.Player(playerApiId, 0L)));
    }

    private static void appendBucket(List<PickCounts.Cards> listed, List<PickCounts.Cards> counts,
                                     CardsBucket bucket) {
        if (bucket == null || listed.stream().anyMatch(row -> row.bucket() == bucket)) {
            return;
        }
        listed.add(counts.stream()
                .filter(row -> row.bucket() == bucket)
                .findFirst()
                .orElseGet(() -> new PickCounts.Cards(bucket, 0L)));
    }

    private static boolean sameScore(PickCounts.ExactScore row, Integer homeGoals, Integer awayGoals) {
        return Objects.equals(row.homeGoals(), homeGoals) && Objects.equals(row.awayGoals(), awayGoals);
    }

    private static boolean scoreIsLive(FixturePort.MatchTruth truth, PickCounts.ExactScore count) {
        return truth != null
                && truth.goalsHome() != null
                && truth.goalsAway() != null
                && truth.goalsHome().equals(count.homeGoals())
                && truth.goalsAway().equals(count.awayGoals());
    }

    private static Set<Long> scorers(FixturePort.MatchTruth truth) {
        return truth == null ? Set.of() : new LinkedHashSet<>(truth.scorerApiIds());
    }

    private static Set<Long> assists(FixturePort.MatchTruth truth) {
        return truth == null ? Set.of() : new LinkedHashSet<>(truth.assistApiIds());
    }

    private static int percent(long count, long total) {
        return (int) Math.round(count * 100.0 / total);
    }
}
