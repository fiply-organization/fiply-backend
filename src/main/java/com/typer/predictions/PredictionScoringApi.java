package com.typer.predictions;

import java.util.List;

public interface PredictionScoringApi {

    List<PredictionToScore> findMatchPredictions(long fixtureApiId);

    void applyOutcomes(long fixtureApiId, List<BetOutcome> outcomes);
}
