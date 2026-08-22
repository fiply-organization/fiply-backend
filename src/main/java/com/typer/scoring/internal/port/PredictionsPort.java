package com.typer.scoring.internal.port;

import com.typer.predictions.BetOutcome;
import com.typer.predictions.PredictionToScore;

import java.util.List;

public interface PredictionsPort {

    List<PredictionToScore> findMatchPredictions(long fixtureApiId);

    void applyOutcomes(long fixtureApiId, List<BetOutcome> outcomes);
}
