package com.typer.predictions.internal.port;

import com.typer.shared.game.SeasonMarketType;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public interface CompetitionPort {

    Optional<SeasonView> currentSeason(long leagueApiId);

    List<CompetitionSeasonView> currentSeasons();

    Set<Long> seasonTeamApiIds(long leagueApiId);

    Set<Long> seasonPlayerApiIds(long leagueApiId);

    Map<Long, String> teamNames(Collection<Long> teamApiIds);

    Map<Long, String> playerNames(Collection<Long> playerApiIds);

    Optional<SeasonOutcomeView> finishedSeasonOutcome(long leagueApiId, int seasonYear);

    List<CompetitionRef> competitions();

    record CompetitionRef(long apiId, String name, String logo) {
    }

    record SeasonOutcomeView(Map<SeasonMarketType, Long> winners) {
    }

    record CompetitionSeasonView(long leagueApiId, SeasonView season) {
    }

    record SeasonView(int year, String label, OffsetDateTime startsAt, boolean hasStandings) {
    }
}
