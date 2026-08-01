package com.typer.predictions.internal.port;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public interface CompetitionPort {

    Optional<SeasonView> currentSeason(long leagueApiId);

    Set<Long> seasonTeamApiIds(long leagueApiId);

    Set<Long> seasonPlayerApiIds(long leagueApiId);

    Map<Long, String> teamNames(Collection<Long> teamApiIds);

    Map<Long, String> playerNames(Collection<Long> playerApiIds);

    record SeasonView(int year, String label, OffsetDateTime firstKickoff, boolean hasStandings) {
    }
}
