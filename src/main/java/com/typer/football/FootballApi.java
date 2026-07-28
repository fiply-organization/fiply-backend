package com.typer.football;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface FootballApi {

    List<CompetitionInfo> competitions();

    List<CompetitionDayCount> fixtureCounts(LocalDate date);

    List<FixtureInfo> fixtures(long leagueApiId, LocalDate date);

    Optional<FixtureInfo> fixture(long fixtureApiId);

    List<PlayerCandidate> fixtureSquads(long fixtureApiId);

    List<FixtureEventInfo> fixtureEvents(long fixtureApiId);

    Optional<FixtureLineups> fixtureLineups(long fixtureApiId);

    Optional<FixtureStatistics> fixtureStatistics(long fixtureApiId);

    Optional<FixtureForm> fixtureForm(long fixtureApiId, Long competitionApiId);

    List<StandingRow> standings(long leagueApiId);

    CompetitionLeaders competitionLeaders(long leagueApiId);

    List<PlayerCandidate> competitionPlayers(long leagueApiId, String search);

    List<TeamInfo> competitionTeams(long leagueApiId, String search);

    Map<Long, String> playerNames(long fixtureApiId, Collection<Long> playerApiIds);

    Optional<FixtureResultSnapshot> resultSnapshot(long fixtureApiId);
}
