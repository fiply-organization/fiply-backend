package com.typer.scoring.internal.adapter;

import com.typer.predictions.BetOutcome;
import com.typer.predictions.PredictionScoringApi;
import com.typer.predictions.PredictionToScore;
import com.typer.scoring.internal.port.PredictionsPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
class PredictionsScoringAdapter implements PredictionsPort {

    private final PredictionScoringApi predictionScoringApi;

    @Override
    public List<PredictionToScore> findMatchPredictions(long fixtureApiId) {
        return predictionScoringApi.findMatchPredictions(fixtureApiId);
    }

    @Override
    public void applyOutcomes(long fixtureApiId, List<BetOutcome> outcomes) {
        predictionScoringApi.applyOutcomes(fixtureApiId, outcomes);
    }
}
