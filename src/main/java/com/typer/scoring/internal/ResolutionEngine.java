package com.typer.scoring.internal;

import com.typer.groups.RulesetPoints;
import com.typer.predictions.BetOutcome;
import com.typer.predictions.PredictionToScore;
import com.typer.scoring.internal.port.FootballResultsPort.MatchResult;
import com.typer.shared.game.CardsBucket;
import com.typer.shared.game.PredictionOutcome;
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
            case SCORER -> result.scorerApiIds().contains(prediction.playerApiId()) ? PredictionOutcome.HIT : PredictionOutcome.MISS;
            case ASSIST -> result.assistApiIds().contains(prediction.playerApiId()) ? PredictionOutcome.HIT : PredictionOutcome.MISS;
            case CARDS -> CardsBucket.fromTotalCards(result.totalCards()) == prediction.cardsBucket() ? PredictionOutcome.HIT : PredictionOutcome.MISS;
        };
        return new BetOutcome(prediction.predictionId(), outcome, ruleset.pointsFor(prediction.type(), outcome));
    }

    private PredictionOutcome scoreExactScore(PredictionToScore prediction, MatchResult result) {
        int actualHome = result.goalsHome();
        int actualAway = result.goalsAway();
        if (prediction.homeGoals() == actualHome && prediction.awayGoals() == actualAway) {
            return PredictionOutcome.EXACT_HIT;
        }
        if (Integer.signum(prediction.homeGoals() - prediction.awayGoals()) == Integer.signum(actualHome - actualAway)) {
            return PredictionOutcome.WINNER_HIT;
        }
        return PredictionOutcome.MISS;
    }
}
