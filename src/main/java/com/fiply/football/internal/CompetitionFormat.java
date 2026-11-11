package com.fiply.football.internal;

import com.fiply.football.KnockoutRound;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.Season;

import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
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

    static OffsetDateTime tableStageStart(List<Fixture> fixtures) {
        return fixtures.stream()
                .filter(fixture -> KnockoutRound.of(fixture.getRound()).isEmpty())
                .map(Fixture::getKickoffAt)
                .filter(Objects::nonNull)
                .min(OffsetDateTime::compareTo)
                .orElse(null);
    }

    static boolean isQualifying(Fixture fixture, OffsetDateTime tableStageStarts) {
        if (fixture.getRound().toLowerCase(Locale.ROOT).contains("qualif")) {
            return true;
        }
        return tableStageStarts != null && fixture.getKickoffAt() != null
                && fixture.getKickoffAt().isBefore(tableStageStarts);
    }

    private static boolean isFinal(Fixture fixture) {
        if (fixture.getRound() == null) {
            return false;
        }
        return Arrays.stream(fixture.getRound().toLowerCase(Locale.ROOT).split("[^a-z]+"))
                .anyMatch("final"::equals);
    }
}
