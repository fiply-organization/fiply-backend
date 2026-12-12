package com.fiply.scoring.internal;

import com.fiply.groups.RulesetPoints;
import com.fiply.predictions.BetOutcome;
import com.fiply.predictions.ExactScoreRule;
import com.fiply.predictions.PredictionToScore;
import com.fiply.scoring.internal.port.FootballResultsPort.MatchResult;
import com.fiply.shared.game.PredictionOutcome;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
class ResolutionEngine {

    List<BetOutcome> resolve(MatchResult result, List<PredictionToScore> predictions, RulesetPoints ruleset) {
        return predictions.stream()
                .map(prediction -> score(prediction, result, ruleset))
                .toList();
    }

    private BetOutcome score(PredictionToScore prediction, MatchResult result, RulesetPoints ruleset) {
        PredictionOutcome outcome = switch (prediction.type()) {
            case EXACT_SCORE -> scoreExactScore(prediction, result);
            case SCORER -> hitIf(prediction.playerApiId() == null
                    ? !result.anyScorerGoal()
                    : result.scorerApiIds().contains(prediction.playerApiId()));
            case ASSIST -> hitIf(prediction.playerApiId() == null
                    ? !result.anyAssistedGoal()
                    : result.assistApiIds().contains(prediction.playerApiId()));
            case CARDS -> hitIf(prediction.cardsBucket().covers(result.totalCards()));
        };
        return new BetOutcome(prediction.predictionId(), outcome, ruleset.pointsFor(prediction.type(), outcome),
                ruleset.maxFor(prediction.type()));
    }

    private static PredictionOutcome hitIf(boolean hit) {
        return hit ? PredictionOutcome.HIT : PredictionOutcome.MISS;
    }

    private PredictionOutcome scoreExactScore(PredictionToScore prediction, MatchResult result) {
        return ExactScoreRule.outcome(
                prediction.homeGoals(), prediction.awayGoals(), result.goalsHome(), result.goalsAway());
    }
}
