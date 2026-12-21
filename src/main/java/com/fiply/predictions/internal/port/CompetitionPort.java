package com.fiply.predictions.internal.port;

import com.fiply.football.FixtureLineups;
import com.fiply.shared.game.CompetitionSeason;
import com.fiply.shared.game.SeasonMarketType;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public interface CompetitionPort {

    Optional<SeasonView> currentSeason(long leagueApiId);

    List<CompetitionSeasonView> currentSeasons();

    Optional<SeasonView> season(long leagueApiId, int seasonYear);

    Map<CompetitionSeason, SeasonView> seasons(Collection<CompetitionSeason> seasons);

    Set<Long> seasonTeamApiIds(long leagueApiId);

    Set<Long> seasonPlayerApiIds(long leagueApiId);

    Map<Long, CandidateRef> teamRefs(Collection<Long> teamApiIds);

    Map<Long, CandidateRef> playerRefs(long leagueApiId, Collection<Long> playerApiIds);

    PlayerPastSeason playerPastSeason(long leagueApiId, Collection<Long> playerApiIds);

    Optional<SeasonOutcomeView> finishedSeasonOutcome(long leagueApiId, int seasonYear);

    boolean seasonPlayedOut(long leagueApiId, int seasonYear);

    List<CompetitionRef> competitions();

    record CompetitionRef(long apiId, String name, String logo) {
    }

    record CandidateRef(long apiId, String name, String imageUrl, Integer shirtNumber, FixtureLineups.Kit kit) {
    }

    record PlayerPastSeason(String label, Map<Long, PastFigures> figures) {
    }

    record PastFigures(Integer goals, Integer assists, Integer cleanSheets) {
    }

    record SeasonOutcomeView(Map<SeasonMarketType, Set<Long>> winners, boolean decidedByFinal, LocalDate lastMatchDay) {
    }

    record CompetitionSeasonView(long leagueApiId, SeasonView season) {
    }

    record SeasonView(int year, String label, OffsetDateTime startsAt, boolean singleTable,
                      boolean relegationZone, boolean knockout, boolean decidedByFinal,
                      OffsetDateTime leaguePhaseStartsAt, OffsetDateTime bracketStartsAt, boolean playOffsOver) {

        public boolean leaguePhase() {
            return decidedByFinal && singleTable && !knockout;
        }
    }
}
