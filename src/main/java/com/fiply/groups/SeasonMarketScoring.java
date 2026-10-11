package com.fiply.groups;

import com.fiply.shared.game.SeasonMarketType;

public final class SeasonMarketScoring {

    private SeasonMarketScoring() {
    }

    public static int pointsFor(SeasonMarketType type, boolean decidedByFinal) {
        return switch (type) {
            case COMPETITION_WINNER -> decidedByFinal ? 20 : 30;
            case RUNNER_UP -> 10;
            case WORST_RELEGATED -> 15;
            case LEAGUE_PHASE_WINNER -> 30;
            case LEAGUE_PHASE_LAST -> 15;
            case TOP_SCORER -> 20;
            case TOP_ASSISTS, MOST_CLEAN_SHEETS_GK, MOST_CLEAN_SHEETS_DEF -> 10;
        };
    }
}
