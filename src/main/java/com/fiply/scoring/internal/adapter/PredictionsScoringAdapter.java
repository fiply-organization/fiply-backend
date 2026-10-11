package com.fiply.scoring.internal.adapter;

import com.fiply.predictions.BetOutcome;
import com.fiply.predictions.PredictionScoringApi;
import com.fiply.predictions.PredictionToScore;
import com.fiply.scoring.internal.port.PredictionsPort;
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
