package com.fiply.predictions;

import java.time.Instant;
import java.util.List;

public interface PredictionScoringApi {

    void holdSettlementLock();

    List<PredictionToScore> findMatchPredictions(long fixtureApiId);

    void applyOutcomes(long fixtureApiId, List<BetOutcome> outcomes);

    List<OpenMatchBets> openMatchBetsKickedOffBefore(Instant kickoffBefore, int limit);
}
