package com.typer.predictions.internal;

import com.typer.predictions.internal.port.CompetitionPort;
import com.typer.shared.game.SeasonMarketType;

import java.util.Arrays;
import java.util.List;

final class SeasonMarketAvailability {

    private SeasonMarketAvailability() {
    }

    static List<SeasonMarketType> offeredFor(CompetitionPort.SeasonView season) {
        return Arrays.stream(SeasonMarketType.values())
                .filter(type -> isOffered(type, season))
                .toList();
    }

    static boolean isOffered(SeasonMarketType type, CompetitionPort.SeasonView season) {
        return switch (type) {
            case COMPETITION_WINNER, RUNNER_UP -> season.singleTable() || season.knockout();
            case WORST_RELEGATED -> season.singleTable() && season.relegationZone();
            case TOP_SCORER, TOP_ASSISTS, MOST_CLEAN_SHEETS_GK, MOST_CLEAN_SHEETS_DEF -> true;
        };
    }
}
