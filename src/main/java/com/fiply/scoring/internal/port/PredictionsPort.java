package com.fiply.scoring.internal.port;

import com.fiply.predictions.BetOutcome;
import com.fiply.predictions.OpenMatchBets;
import com.fiply.predictions.PredictionToScore;

import java.time.Instant;
import java.util.List;

public interface PredictionsPort {

    void holdSettlementLock();

    List<PredictionToScore> findMatchPredictions(long fixtureApiId);

    void applyOutcomes(long fixtureApiId, List<BetOutcome> outcomes);

    List<OpenMatchBets> openMatchBetsKickedOffBefore(Instant kickoffBefore, int limit);
}
