package com.typer.football;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public interface FootballApi {

    List<CompetitionInfo> competitions();

    List<FixtureInfo> fixtures(long leagueApiId, LocalDate date);

    List<FixtureInfo> fixtures(LocalDate date);

    List<FixtureInfo> fixtures(YearMonth month);

    Optional<FixtureInfo> fixture(long fixtureApiId);

    List<PlayerCandidate> fixtureSquads(long fixtureApiId);

    List<FixtureEventInfo> fixtureEvents(long fixtureApiId);

    Optional<FixtureLineups> fixtureLineups(long fixtureApiId);

    Optional<FixtureStatistics> fixtureStatistics(long fixtureApiId);

    Optional<FixtureForm> fixtureForm(long fixtureApiId, Long competitionApiId);

    Optional<SeasonInfo> currentSeason(long leagueApiId);

    List<SeasonInfo> currentSeasons();

    Set<Long> seasonTeamApiIds(long leagueApiId);

    Set<Long> seasonPlayerApiIds(long leagueApiId);

    Optional<SeasonOutcome> finishedSeasonOutcome(long leagueApiId, int seasonYear);

    List<StandingRow> standings(long leagueApiId);

    CompetitionLeaders competitionLeaders(long leagueApiId);

    List<PlayerCandidate> competitionPlayers(long leagueApiId, String search);

    List<TeamCandidate> competitionTeams(long leagueApiId, String search);

    Map<Long, String> playerNames(long fixtureApiId, Collection<Long> playerApiIds);

    Map<Long, String> teamNames(Collection<Long> teamApiIds);

    Map<Long, String> playerNames(Collection<Long> playerApiIds);

    Optional<FixtureResultSnapshot> resultSnapshot(long fixtureApiId);

    Map<Long, Long> fixtureLeagues(Collection<Long> fixtureApiIds);

    List<FixtureInfo> fixturesNewestFirst(Collection<Long> apiIds, OffsetDateTime before, Long beforeApiId, int limit);
}
