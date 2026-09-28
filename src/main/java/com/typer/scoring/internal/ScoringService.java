package com.typer.scoring.internal;

import com.typer.predictions.BetOutcome;
import com.typer.predictions.PredictionToScore;
import com.typer.scoring.internal.port.FootballResultsPort;
import com.typer.scoring.internal.port.FootballResultsPort.MatchResult;
import com.typer.scoring.internal.port.PredictionsPort;
import com.typer.scoring.internal.port.RulesetPort;
import com.typer.shared.game.PredictionOutcome;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
class ScoringService {

    private final FootballResultsPort footballResultsPort;
    private final PredictionsPort predictionsPort;
    private final RulesetPort rulesetPort;
    private final ResolutionEngine resolutionEngine;

    void rescore(long fixtureApiId) {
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

    void voidPostponed(long fixtureApiId) {
        if (!footballResultsPort.isPostponed(fixtureApiId)) {
            log.info("Fixture apiId={} is no longer postponed, its predictions stand", fixtureApiId);
            return;
        }
        voidFixture(fixtureApiId);
    }

    void voidFixture(long fixtureApiId) {
        List<PredictionToScore> predictions = predictionsPort.findMatchPredictions(fixtureApiId);
        if (predictions.isEmpty()) {
            return;
        }
        List<BetOutcome> outcomes = predictions.stream()
                .map(prediction -> new BetOutcome(prediction.predictionId(), PredictionOutcome.VOID, 0))
                .toList();
        predictionsPort.applyOutcomes(fixtureApiId, outcomes);
    }
}
