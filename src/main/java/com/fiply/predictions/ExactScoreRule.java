package com.fiply.predictions;

import com.fiply.shared.game.PredictionOutcome;

public final class ExactScoreRule {

    private ExactScoreRule() {
    }

    public static PredictionOutcome outcome(int predictedHome, int predictedAway, int actualHome, int actualAway) {
        if (predictedHome == actualHome && predictedAway == actualAway) {
            return PredictionOutcome.EXACT_HIT;
        }
        if (Integer.signum(predictedHome - predictedAway) == Integer.signum(actualHome - actualAway)) {
            return PredictionOutcome.WINNER_HIT;
        }
        return PredictionOutcome.MISS;
    }
}
