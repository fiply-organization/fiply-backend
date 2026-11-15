package com.fiply.scoring.internal;

import com.fiply.football.FixtureStatus;
import com.fiply.predictions.BetOutcome;
import com.fiply.predictions.OpenMatchBets;
import com.fiply.predictions.PredictionToScore;
import com.fiply.scoring.internal.port.FootballResultsPort;
import com.fiply.scoring.internal.port.FootballResultsPort.MatchCard;
import com.fiply.scoring.internal.port.FootballResultsPort.MatchResult;
import com.fiply.scoring.internal.port.PredictionsPort;
import com.fiply.scoring.internal.port.RulesetPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ScoringService {

    static final Duration SETTLEMENT_GRACE = Duration.ofHours(3);
    static final int UNSETTLED_LIMIT = 200;

    private final FootballResultsPort footballResultsPort;
    private final PredictionsPort predictionsPort;
    private final RulesetPort rulesetPort;
    private final ResolutionEngine resolutionEngine;
    private final Clock clock;

    @Transactional
    public void rescore(long fixtureApiId) {
        predictionsPort.holdSettlementLock();
        Optional<MatchResult> result = footballResultsPort.result(fixtureApiId);
        if (result.isEmpty() || !result.get().finished()) {
            log.info("Skipping rescore for fixture apiId={}: result not finished", fixtureApiId);
            return;
        }
        if (!result.get().hasScore()) {
            log.warn("Fixture apiId={} is finished but carries no score, voiding its predictions "
                    + "instead of settling them against a fabricated 0-0", fixtureApiId);
            voidFixture(fixtureApiId);
            return;
        }
        List<PredictionToScore> predictions = predictionsPort.findMatchPredictions(fixtureApiId);
        if (predictions.isEmpty()) {
            return;
        }
        List<BetOutcome> outcomes = resolutionEngine.resolve(result.get(), predictions, rulesetPort.defaultRuleset());
        predictionsPort.applyOutcomes(fixtureApiId, outcomes);
    }

    public List<UnsettledMatch> unsettledMatches() {
        Instant kickoffBefore = clock.instant().minus(SETTLEMENT_GRACE);
        List<OpenMatchBets> open = predictionsPort.openMatchBetsKickedOffBefore(kickoffBefore, UNSETTLED_LIMIT);
        Map<Long, MatchCard> cards = footballResultsPort.matches(open.stream().map(OpenMatchBets::fixtureApiId).toList())
                .stream()
                .collect(Collectors.toMap(MatchCard::fixtureApiId, Function.identity(), (first, second) -> first));
        return open.stream()
                .map(bets -> unsettled(bets, cards.get(bets.fixtureApiId())))
                .toList();
    }

    private static UnsettledMatch unsettled(OpenMatchBets bets, MatchCard card) {
        if (card == null) {
            return new UnsettledMatch(bets.fixtureApiId(), null, null, null, null, null, bets.bets(), false);
        }
        return new UnsettledMatch(bets.fixtureApiId(), card.leagueApiId(), card.home(), card.away(), card.kickoffAt(),
                card.status(), bets.bets(), card.status() == FixtureStatus.FINISHED);
    }

    @Transactional
    void voidFixture(long fixtureApiId) {
        predictionsPort.holdSettlementLock();
        List<PredictionToScore> predictions = predictionsPort.findMatchPredictions(fixtureApiId);
        if (predictions.isEmpty()) {
            return;
        }
        List<BetOutcome> outcomes = predictions.stream()
                .map(prediction -> BetOutcome.voided(prediction.predictionId()))
                .toList();
        predictionsPort.applyOutcomes(fixtureApiId, outcomes);
    }
}
