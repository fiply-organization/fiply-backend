package com.typer.football.internal;

import com.typer.football.internal.domain.Fixture;
import com.typer.football.internal.domain.FixtureRepository;
import com.typer.football.internal.domain.League;
import com.typer.football.internal.domain.Season;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

final class CompetitionFormat {

    private static final String KNOCKOUT_TYPE = "Cup";

    private CompetitionFormat() {
    }

    static boolean isKnockout(League league, Set<Long> leaguePhaseApiIds) {
        return KNOCKOUT_TYPE.equalsIgnoreCase(league.getType()) && !leaguePhaseApiIds.contains(league.getApiId());
    }

    static boolean hasLeaguePhase(League league, Set<Long> leaguePhaseApiIds) {
        return leaguePhaseApiIds.contains(league.getApiId());
    }

    static boolean isDecidedByFinal(League league, Set<Long> leaguePhaseApiIds) {
        return isKnockout(league, leaguePhaseApiIds) || hasLeaguePhase(league, leaguePhaseApiIds);
    }

    static Optional<Fixture> playedFinal(FixtureRepository fixtureRepository, Season season) {
        return fixtureRepository.findFinishedFinalCandidates(season).stream()
                .filter(CompetitionFormat::isFinal)
                .findFirst();
    }

    private static boolean isFinal(Fixture fixture) {
        if (fixture.getRound() == null) {
            return false;
        }
        return Arrays.stream(fixture.getRound().toLowerCase(Locale.ROOT).split("[^a-z]+"))
                .anyMatch("final"::equals);
    }
}
