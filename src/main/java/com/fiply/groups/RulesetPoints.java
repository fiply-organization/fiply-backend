package com.fiply.groups;

import com.fiply.shared.game.BetType;
import com.fiply.shared.game.PredictionOutcome;

import java.math.BigDecimal;

public record RulesetPoints(
        int exactScore,
        int winner,
        int scorer,
        int assist,
        int cards,
        BigDecimal oddMultiplier
) {

    public int pointsFor(BetType type, PredictionOutcome outcome) {
        if (outcome == PredictionOutcome.VOID) {
            return 0;
        }
        return switch (type) {
            case EXACT_SCORE -> switch (outcome) {
                case EXACT_HIT -> exactScore;
                case WINNER_HIT -> winner;
                default -> 0;
            };
            case SCORER -> outcome == PredictionOutcome.HIT ? scorer : 0;
            case ASSIST -> outcome == PredictionOutcome.HIT ? assist : 0;
            case CARDS -> outcome == PredictionOutcome.HIT ? cards : 0;
        };
    }

    public int maxFor(BetType type) {
        return switch (type) {
            case EXACT_SCORE -> Math.max(exactScore, winner);
            case SCORER -> scorer;
            case ASSIST -> assist;
            case CARDS -> cards;
        };
    }
}
