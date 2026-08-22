package com.typer.predictions.internal;

import com.typer.predictions.internal.domain.PickCounts;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.FixturePort;
import com.typer.shared.game.BetType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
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

    @Transactional(readOnly = true)
    public PredictionDistribution distribution(long fixtureApiId, UUID groupId) {
        FixturePort.FixtureView fixture = fixturePort.find(fixtureApiId)
                .orElseThrow(() -> new FixtureNotFoundException(fixtureApiId));
        if (!predictionLock.isLocked(fixture)) {
            return new PredictionDistribution(fixtureApiId, false, List.of());
        }
        FixturePort.MatchTruth truth = fixturePort.matchTruth(fixtureApiId).orElse(null);

        List<PredictionDistribution.MarketDistribution> markets = new ArrayList<>();
        addMarket(markets, exactScoreMarket(fixtureApiId, truth));
        addMarket(markets, playerMarket(fixtureApiId, BetType.SCORER, scorers(truth)));
        addMarket(markets, playerMarket(fixtureApiId, BetType.ASSIST, assists(truth)));
        addMarket(markets, cardsMarket(fixtureApiId, truth));
        return new PredictionDistribution(fixtureApiId, true, List.copyOf(markets));
    }

    private void addMarket(List<PredictionDistribution.MarketDistribution> markets,
                           Optional<PredictionDistribution.MarketDistribution> market) {
        market.ifPresent(markets::add);
    }

    private Optional<PredictionDistribution.MarketDistribution> exactScoreMarket(long fixtureApiId,
                                                                                FixturePort.MatchTruth truth) {
        List<PickCounts.ExactScore> counts = repository.countExactScorePicks(fixtureApiId);
        long total = counts.stream().mapToLong(PickCounts.ExactScore::total).sum();
        if (total == 0) {
            return Optional.empty();
        }
        List<PredictionDistribution.MarketOption> options = counts.stream()
                .limit(TOP_OPTIONS)
                .map(count -> new PredictionDistribution.MarketOption(
                        count.homeGoals(),
                        count.awayGoals(),
                        null,
                        null,
                        count.total(),
                        percent(count.total(), total),
                        scoreIsLive(truth, count)))
                .toList();
        return Optional.of(new PredictionDistribution.MarketDistribution(BetType.EXACT_SCORE, total, options));
    }

    private Optional<PredictionDistribution.MarketDistribution> playerMarket(long fixtureApiId, BetType type,
                                                                            Set<Long> livePlayerApiIds) {
        List<PickCounts.Player> counts = repository.countPlayerPicks(fixtureApiId, type);
        long total = counts.stream().mapToLong(PickCounts.Player::total).sum();
        if (total == 0) {
            return Optional.empty();
        }
        List<PickCounts.Player> top = counts.stream().limit(TOP_OPTIONS).toList();
        Map<Long, String> names = fixturePort.playerNames(fixtureApiId, top.stream()
                .map(PickCounts.Player::playerApiId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        List<PredictionDistribution.MarketOption> options = top.stream()
                .map(count -> new PredictionDistribution.MarketOption(
                        null,
                        null,
                        new PredictionDistribution.PlayerRef(count.playerApiId(), names.get(count.playerApiId())),
                        null,
                        count.total(),
                        percent(count.total(), total),
                        livePlayerApiIds.contains(count.playerApiId())))
                .toList();
        return Optional.of(new PredictionDistribution.MarketDistribution(type, total, options));
    }

    private Optional<PredictionDistribution.MarketDistribution> cardsMarket(long fixtureApiId,
                                                                           FixturePort.MatchTruth truth) {
        List<PickCounts.Cards> counts = repository.countCardsPicks(fixtureApiId);
        long total = counts.stream().mapToLong(PickCounts.Cards::total).sum();
        if (total == 0) {
            return Optional.empty();
        }
        List<PredictionDistribution.MarketOption> options = counts.stream()
                .limit(TOP_OPTIONS)
                .map(count -> new PredictionDistribution.MarketOption(
                        null,
                        null,
                        null,
                        count.bucket(),
                        count.total(),
                        percent(count.total(), total),
                        truth != null && count.bucket() == truth.cardsBucket()))
                .toList();
        return Optional.of(new PredictionDistribution.MarketDistribution(BetType.CARDS, total, options));
    }

    private static boolean scoreIsLive(FixturePort.MatchTruth truth, PickCounts.ExactScore count) {
        return truth != null
                && truth.goalsHome() != null
                && truth.goalsAway() != null
                && truth.goalsHome().equals(count.homeGoals())
                && truth.goalsAway().equals(count.awayGoals());
    }

    private static Set<Long> scorers(FixturePort.MatchTruth truth) {
        return truth == null ? Set.of() : truth.scorerApiIds();
    }

    private static Set<Long> assists(FixturePort.MatchTruth truth) {
        return truth == null ? Set.of() : truth.assistApiIds();
    }

    private static int percent(long count, long total) {
        return (int) Math.round(count * 100.0 / total);
    }
}
