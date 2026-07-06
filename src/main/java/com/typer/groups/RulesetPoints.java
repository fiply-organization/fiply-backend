package com.typer.groups;

import com.typer.shared.game.BetType;
import com.typer.shared.game.PredictionOutcome;

import java.math.BigDecimal;

public record RulesetPoints(
        int exactScore,
        int winner,
        int scorer,
        int assist,
        int cards,
        int seasonMarket,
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
}
