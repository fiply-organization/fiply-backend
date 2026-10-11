package com.fiply.scoring.internal.port;

import com.fiply.predictions.BetOutcome;
import com.fiply.predictions.PredictionToScore;

import java.util.List;

public interface PredictionsPort {

    List<PredictionToScore> findMatchPredictions(long fixtureApiId);

    void applyOutcomes(long fixtureApiId, List<BetOutcome> outcomes);
}
