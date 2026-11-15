package com.fiply.football.internal;

import com.fiply.football.FixtureLineups;
import com.fiply.football.FixtureStatistics;
import com.fiply.football.PlayerCandidate;
import com.fiply.football.TeamInfo;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureEventRepository;
import com.fiply.football.internal.domain.FixtureLineup;
import com.fiply.football.internal.domain.FixtureLineupPlayer;
import com.fiply.football.internal.domain.FixtureLineupRepository;
import com.fiply.football.internal.domain.FixtureSide;
import com.fiply.football.internal.domain.FixtureStatistic;
import com.fiply.football.internal.domain.FixtureStatisticRepository;
import com.fiply.football.internal.domain.Player;
import com.fiply.football.internal.domain.PlayerCleanSheetCount;
import com.fiply.football.internal.domain.PlayerEventCount;
import com.fiply.football.internal.domain.PlayerRepository;
import com.fiply.football.internal.domain.PlayerStatisticRepository;
import com.fiply.football.internal.domain.SquadMember;
import com.fiply.football.internal.domain.SquadMemberRepository;
import com.fiply.football.internal.domain.Team;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
class MatchDetails {

    private static final Duration LINEUPS_AVAILABLE_BEFORE_KICKOFF = Duration.ofHours(1);

    private final SquadMemberRepository squadMemberRepository;
    private final PlayerRepository playerRepository;
    private final FixtureLineupRepository lineupRepository;
    private final FixtureStatisticRepository fixtureStatisticRepository;
    private final FixtureEventRepository fixtureEventRepository;
    private final PlayerStatisticRepository playerStatisticRepository;
    private final TeamKits teamKits;
    private final MediaUrls mediaUrls;
    private final SeasonLabels seasonLabels;
    private final boolean personPhotos;

    MatchDetails(SquadMemberRepository squadMemberRepository,
                 PlayerRepository playerRepository,
                 FixtureLineupRepository lineupRepository,
                 FixtureStatisticRepository fixtureStatisticRepository,
                 FixtureEventRepository fixtureEventRepository,
                 PlayerStatisticRepository playerStatisticRepository,
                 TeamKits teamKits,
                 MediaUrls mediaUrls,
                 SeasonLabels seasonLabels,
                 @Value("${app.football.person-photos:false}") boolean personPhotos) {
        this.squadMemberRepository = squadMemberRepository;
        this.playerRepository = playerRepository;
        this.lineupRepository = lineupRepository;
        this.fixtureStatisticRepository = fixtureStatisticRepository;
        this.fixtureEventRepository = fixtureEventRepository;
        this.playerStatisticRepository = playerStatisticRepository;
        this.teamKits = teamKits;
        this.mediaUrls = mediaUrls;
        this.seasonLabels = seasonLabels;
        this.personPhotos = personPhotos;
    }

    FixtureLineups lineups(Fixture fixture) {
        long fixtureApiId = fixture.getApiId();
        Map<Long, FixtureLineup> byTeam = lineupsByTeam(fixtureApiId);
        Map<Long, FixtureLineups.Kit> kits = matchKits(fixture, byTeam);
        Map<Long, PlayerCandidate> seasonNumbers = squad(fixture, byTeam, kits).stream()
                .collect(Collectors.toMap(PlayerCandidate::apiId, Function.identity(), (first, second) -> first));
        return new FixtureLineups(
                fixtureApiId,
                fixture.getKickoffAt().minus(LINEUPS_AVAILABLE_BEFORE_KICKOFF),
                !byTeam.isEmpty(),
                toTeamLineup(fixture.getHomeTeam(), byTeam.get(fixture.getHomeTeam().getApiId()), seasonNumbers,
                        kits.get(fixture.getHomeTeam().getApiId())),
                toTeamLineup(fixture.getAwayTeam(), byTeam.get(fixture.getAwayTeam().getApiId()), seasonNumbers,
                        kits.get(fixture.getAwayTeam().getApiId())));
    }

    FixtureStatistics statistics(Fixture fixture) {
        long fixtureApiId = fixture.getApiId();
        Map<Long, FixtureStatistic> byTeam = fixtureStatisticRepository.findByFixtureApiId(fixtureApiId).stream()
                .collect(Collectors.toMap(row -> row.getTeam().getApiId(), Function.identity(), (first, second) -> first));
        return new FixtureStatistics(
                fixtureApiId,
                !byTeam.isEmpty(),
                toTeamStatistics(fixture.getHomeTeam(), byTeam.get(fixture.getHomeTeam().getApiId())),
                toTeamStatistics(fixture.getAwayTeam(), byTeam.get(fixture.getAwayTeam().getApiId())));
    }

    List<PlayerCandidate> squad(Fixture fixture) {
        Map<Long, FixtureLineup> lineups = lineupsByTeam(fixture.getApiId());
        return squad(fixture, lineups, matchKits(fixture, lineups));
    }

    private List<PlayerCandidate> squad(Fixture fixture, Map<Long, FixtureLineup> lineups,
                                        Map<Long, FixtureLineups.Kit> kits) {
        List<SquadEntry> entries = squadEntries(fixture, lineups);
        Set<Long> squad = entries.stream().map(SquadEntry::apiId).collect(Collectors.toSet());
        Map<Long, Long> goals = toCountMap(fixtureEventRepository.countSeasonGoalsByPlayer(fixture.getSeason(), squad));
        Map<Long, Long> assists = toCountMap(fixtureEventRepository.countSeasonAssistsByPlayer(fixture.getSeason(), squad));
        Map<Long, Integer> cleanSheets = toCleanSheetMap(
                playerStatisticRepository.countSeasonCleanSheetsByPlayer(fixture.getSeason(), squad));
        String seasonLabel = seasonLabels.of(fixture.getSeason());
        return entries.stream()
                .map(entry -> toSquadCandidate(entry, goals, assists, cleanSheets, seasonLabel,
                        kits.get(entry.teamApiId())))
                .sorted(Comparator.comparing(PlayerCandidate::teamApiId)
                        .thenComparing(PlayerCandidate::shirtNumber, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    private List<SquadEntry> squadEntries(Fixture fixture, Map<Long, FixtureLineup> lineups) {
        List<Team> teamsWithoutLineup = new ArrayList<>();
        List<FixtureLineupPlayer> lineupPlayers = new ArrayList<>();
        for (Team team : List.of(fixture.getHomeTeam(), fixture.getAwayTeam())) {
            FixtureLineup lineup = lineups.get(team.getApiId());
            if (lineup == null || lineup.getPlayers().isEmpty()) {
                teamsWithoutLineup.add(team);
            } else {
                lineup.getPlayers().stream()
                        .filter(player -> player.getPlayerApiId() != null)
                        .forEach(lineupPlayers::add);
            }
        }
        List<SquadEntry> entries = new ArrayList<>();
        if (!teamsWithoutLineup.isEmpty()) {
            squadMemberRepository.findWithPlayersByTeamIn(teamsWithoutLineup).stream()
                    .map(SquadEntry::of)
                    .forEach(entries::add);
        }
        if (!lineupPlayers.isEmpty()) {
            Map<Long, Player> known = playerRepository.findByApiIdIn(lineupPlayers.stream()
                            .map(FixtureLineupPlayer::getPlayerApiId)
                            .toList()).stream()
                    .collect(Collectors.toMap(Player::getApiId, Function.identity(), (first, second) -> first));
            lineupPlayers.stream()
                    .map(player -> SquadEntry.of(player, known.get(player.getPlayerApiId())))
                    .forEach(entries::add);
        }
        return entries;
    }

    private record SquadEntry(long apiId, String name, String position, Integer shirtNumber, String photo,
                              long teamApiId) {

        static SquadEntry of(SquadMember member) {
            Player player = member.getPlayer();
            return new SquadEntry(player.getApiId(), player.getName(), player.getPosition(), member.getShirtNumber(),
                    player.getPhoto(), member.getTeam().getApiId());
        }

        static SquadEntry of(FixtureLineupPlayer lineupPlayer, Player player) {
            return new SquadEntry(
                    lineupPlayer.getPlayerApiId(),
                    player != null ? player.getName() : lineupPlayer.getPlayerName(),
                    player != null && player.getPosition() != null ? player.getPosition()
                            : lineupPlayer.playerPosition(),
                    lineupPlayer.getShirtNumber(),
                    player == null ? null : player.getPhoto(),
                    lineupPlayer.getLineup().getTeam().getApiId());
        }
    }

    private PlayerCandidate toSquadCandidate(SquadEntry entry, Map<Long, Long> goals,
                                                    Map<Long, Long> assists, Map<Long, Integer> cleanSheets,
                                                    String seasonLabel, FixtureLineups.Kit kit) {
        return new PlayerCandidate(
                entry.apiId(),
                entry.name(),
                entry.position(),
                entry.shirtNumber(),
                personPhoto(entry.photo()),
                entry.teamApiId(),
                goals.getOrDefault(entry.apiId(), 0L).intValue(),
                assists.getOrDefault(entry.apiId(), 0L).intValue(),
                cleanSheets.getOrDefault(entry.apiId(), 0),
                seasonLabel,
                null,
                null,
                kit);
    }

    private Map<Long, FixtureLineup> lineupsByTeam(long fixtureApiId) {
        return lineupRepository.findByFixtureApiId(fixtureApiId).stream()
                .collect(Collectors.toMap(lineup -> lineup.getTeam().getApiId(), Function.identity(), (first, second) -> first));
    }

    private Map<Long, FixtureLineups.Kit> matchKits(Fixture fixture, Map<Long, FixtureLineup> lineups) {
        long home = fixture.getHomeTeam().getApiId();
        long away = fixture.getAwayTeam().getApiId();
        TeamKits.Defaults defaults = teamKits.defaultsOf(List.of(home, away), fixture.getSeason().getYear());
        TeamKits.MatchKits worn = TeamKits.matchKits(lineups.get(home), defaults.options(home, FixtureSide.HOME),
                lineups.get(away), defaults.options(away, FixtureSide.HOME));
        Map<Long, FixtureLineups.Kit> kits = new HashMap<>();
        kits.put(home, worn.home());
        kits.put(away, worn.away());
        return kits;
    }

    private FixtureStatistics.TeamStatistics toTeamStatistics(Team team, FixtureStatistic row) {
        if (row == null) {
            return new FixtureStatistics.TeamStatistics(toTeamInfo(team), null, null, null, null, null, null,
                    null, null, null, null, null, null, null, null);
        }
        return new FixtureStatistics.TeamStatistics(
                toTeamInfo(team),
                row.getPossession(),
                row.getExpectedGoals(),
                row.getShotsTotal(),
                row.getShotsOnGoal(),
                row.getShotsOffGoal(),
                row.getShotsBlocked(),
                row.getGoalkeeperSaves(),
                row.getCornerKicks(),
                row.getFouls(),
                row.getOffsides(),
                row.getYellowCards(),
                row.getRedCards(),
                row.getPassesTotal(),
                row.getPassesAccurate());
    }

    private FixtureLineups.TeamLineup toTeamLineup(Team team, FixtureLineup lineup,
                                                         Map<Long, PlayerCandidate> seasonNumbers,
                                                         FixtureLineups.Kit kit) {
        if (lineup == null) {
            return new FixtureLineups.TeamLineup(toTeamInfo(team), null, kit, null, List.of(), List.of());
        }
        return new FixtureLineups.TeamLineup(
                toTeamInfo(team),
                lineup.getFormation(),
                kit,
                new FixtureLineups.Coach(lineup.getCoachApiId(), lineup.getCoachName(),
                        personPhoto(lineup.getCoachPhoto())),
                toLineupPlayers(lineup, true, seasonNumbers),
                toLineupPlayers(lineup, false, seasonNumbers));
    }

    private String personPhoto(String url) {
        return personPhotos ? url : null;
    }

    private static List<FixtureLineups.LineupPlayer> toLineupPlayers(FixtureLineup lineup, boolean starter,
                                                                    Map<Long, PlayerCandidate> seasonNumbers) {
        return lineup.getPlayers().stream()
                .filter(player -> player.isStarter() == starter)
                .sorted(Comparator.comparing(FixtureLineupPlayer::getShirtNumber, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(player -> toLineupPlayer(player, seasonNumbers.get(player.getPlayerApiId())))
                .toList();
    }

    private static FixtureLineups.LineupPlayer toLineupPlayer(FixtureLineupPlayer player, PlayerCandidate season) {
        return new FixtureLineups.LineupPlayer(
                player.getPlayerApiId(),
                player.getPlayerName(),
                season == null ? null : season.photo(),
                player.getShirtNumber(),
                player.getPosition(),
                player.getGrid(),
                season == null ? null : season.seasonGoals(),
                season == null ? null : season.seasonAssists(),
                season == null ? null : season.seasonCleanSheets());
    }

    private Map<Long, Long> toCountMap(List<PlayerEventCount> counts) {
        return counts.stream()
                .collect(Collectors.toMap(PlayerEventCount::playerApiId, PlayerEventCount::total, Long::sum));
    }

    private Map<Long, Integer> toCleanSheetMap(List<PlayerCleanSheetCount> counts) {
        return counts.stream()
                .collect(Collectors.toMap(PlayerCleanSheetCount::playerApiId, PlayerCleanSheetCount::cleanSheets, Integer::sum));
    }

    private TeamInfo toTeamInfo(Team team) {
        return new TeamInfo(team.getApiId(), team.getName(), team.getCode(), mediaUrls.resolve(team.getLogo()),
                team.getNational());
    }
}
