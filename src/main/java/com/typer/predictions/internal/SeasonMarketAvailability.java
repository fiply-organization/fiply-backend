package com.typer.predictions.internal;

import com.typer.predictions.internal.port.CompetitionPort;
import com.typer.shared.game.SeasonMarketType;

import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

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
            case COMPETITION_WINNER -> season.singleTable() || season.knockout();
            case RUNNER_UP -> season.decidedByFinal() && (season.singleTable() || season.knockout());
            case WORST_RELEGATED -> season.singleTable() && season.relegationZone() && !season.decidedByFinal();
            case LEAGUE_PHASE_WINNER, LEAGUE_PHASE_LAST -> season.leaguePhase();
            case TOP_SCORER, TOP_ASSISTS, MOST_CLEAN_SHEETS_GK, MOST_CLEAN_SHEETS_DEF -> true;
        };
    }

    static OffsetDateTime deadlineFor(SeasonMarketType type, CompetitionPort.SeasonView season) {
        if (!season.leaguePhase()) {
            return season.startsAt();
        }
        return settledInTheBracket(type) ? season.bracketStartsAt() : season.leaguePhaseStartsAt();
    }

    static boolean countsTowardsTotal(SeasonMarketType type, CompetitionPort.SeasonView season,
                                      Set<SeasonMarketType> resolved) {
        return resolved.contains(type) || !opensLater(type, season);
    }

    static boolean opensLater(SeasonMarketType type, CompetitionPort.SeasonView season) {
        return season.leaguePhase() && settledInTheBracket(type) && !season.playOffsOver();
    }

    private static boolean settledInTheBracket(SeasonMarketType type) {
        return type == SeasonMarketType.COMPETITION_WINNER || type == SeasonMarketType.RUNNER_UP;
    }
}
