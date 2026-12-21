package com.fiply.football;

import com.fiply.shared.game.CompetitionSeason;
import com.fiply.shared.game.SeasonMarketType;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public interface FootballApi {

    List<CompetitionInfo> competitions();

    List<FixtureInfo> fixtures(LocalDate date, ZoneId zone);

    List<FixtureInfo> fixtures(YearMonth month, ZoneId zone);

    Optional<FixtureInfo> fixture(long fixtureApiId);

    Optional<List<PlayerCandidate>> fixtureSquads(long fixtureApiId);

    Optional<List<FixtureEventInfo>> fixtureEvents(long fixtureApiId);

    Optional<FixtureLineups> fixtureLineups(long fixtureApiId);

    Optional<FixtureStatistics> fixtureStatistics(long fixtureApiId);

    Optional<FixtureForm> fixtureForm(long fixtureApiId, Long competitionApiId);

    Optional<SeasonInfo> currentSeason(long leagueApiId);

    List<SeasonInfo> currentSeasons();

    Optional<SeasonInfo> season(long leagueApiId, int seasonYear);

    boolean hasSeason(long leagueApiId, int seasonYear);

    List<SeasonInfo> seasons(Collection<CompetitionSeason> seasons);

    Set<Long> seasonTeamApiIds(long leagueApiId);

    Set<Long> seasonPlayerApiIds(long leagueApiId);

    Optional<SeasonOutcome> finishedSeasonOutcome(long leagueApiId, int seasonYear);

    boolean seasonPlayedOut(long leagueApiId, int seasonYear);

    List<StandingRow> standings(long leagueApiId, Integer seasonYear);

    BracketView bracket(long leagueApiId, Integer seasonYear);

    CompetitionLeaders competitionLeaders(long leagueApiId, Integer seasonYear);

    List<PlayerCandidate> competitionPlayers(long leagueApiId, String search, SeasonMarketType market);

    List<TeamCandidate> competitionTeams(long leagueApiId, String search, SeasonMarketType market);

    Map<Long, String> playerNames(long fixtureApiId, Collection<Long> playerApiIds);

    Map<Long, String> playerNames(Collection<Long> fixtureApiIds, Collection<Long> playerApiIds);

    Map<Long, CandidateRef> teamRefs(Collection<Long> teamApiIds);

    Map<Long, CandidateRef> playerRefs(long leagueApiId, Collection<Long> playerApiIds);

    PlayerPastSeason playerPastSeason(long leagueApiId, Collection<Long> playerApiIds);

    Optional<FixtureResultSnapshot> resultSnapshot(long fixtureApiId);

    List<FixtureInfo> fixtures(Collection<Long> apiIds);

    List<FixtureInfo> startedFixtures(long leagueApiId, int seasonYear, OffsetDateTime beforeKickoff,
                                       Long beforeApiId, int limit);

    long countStartedFixtures(long leagueApiId, int seasonYear);
}
