package com.fiply.football.internal;

import com.fiply.football.CandidateRef;
import com.fiply.football.CompetitionLeaders;
import com.fiply.football.PlayerCandidate;
import com.fiply.football.TeamInfo;
import com.fiply.football.internal.domain.FixtureLineupRepository;
import com.fiply.football.internal.domain.FixtureSide;
import com.fiply.football.internal.domain.Player;
import com.fiply.football.internal.domain.PlayerLineupNumber;
import com.fiply.football.internal.domain.PlayerRepository;
import com.fiply.football.internal.domain.PlayerSeasonTotal;
import com.fiply.football.internal.domain.PlayerStatistic;
import com.fiply.football.internal.domain.PlayerStatisticRepository;
import com.fiply.football.internal.domain.SearchText;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SquadMember;
import com.fiply.football.internal.domain.SquadMemberRepository;
import com.fiply.football.internal.domain.Team;
import com.fiply.shared.game.SeasonMarketType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.data.domain.Limit;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Component
class CompetitionPlayers {

    private static final Limit LEADERBOARD_SIZE = Limit.of(5);
    private static final Limit PICKER_SIZE = Limit.of(50);

    private final PlayerStatisticRepository playerStatisticRepository;
    private final SquadMemberRepository squadMemberRepository;
    private final FixtureLineupRepository lineupRepository;
    private final PlayerRepository playerRepository;
    private final PickerHistory pickerHistory;
    private final TeamKits teamKits;
    private final MediaUrls mediaUrls;
    private final SeasonLabels seasonLabels;
    private final boolean personPhotos;

    CompetitionPlayers(PlayerStatisticRepository playerStatisticRepository,
                       SquadMemberRepository squadMemberRepository,
                       FixtureLineupRepository lineupRepository,
                       PlayerRepository playerRepository,
                       PickerHistory pickerHistory,
                       TeamKits teamKits,
                       MediaUrls mediaUrls,
                       SeasonLabels seasonLabels,
                       @Value("${app.football.person-photos:false}") boolean personPhotos) {
        this.playerStatisticRepository = playerStatisticRepository;
        this.squadMemberRepository = squadMemberRepository;
        this.lineupRepository = lineupRepository;
        this.playerRepository = playerRepository;
        this.pickerHistory = pickerHistory;
        this.teamKits = teamKits;
        this.mediaUrls = mediaUrls;
        this.seasonLabels = seasonLabels;
        this.personPhotos = personPhotos;
    }

    CompetitionLeaders leaders(Optional<Season> chosen) {
        if (chosen.isEmpty()) {
            return new CompetitionLeaders(List.of(), List.of(), List.of(), List.of());
        }
        Season season = chosen.get();
        List<PlayerSeasonTotal> scorers = playerStatisticRepository.findTopScorers(season, LEADERBOARD_SIZE);
        List<PlayerSeasonTotal> assists = playerStatisticRepository.findTopAssists(season, LEADERBOARD_SIZE);
        List<PlayerSeasonTotal> goalkeepers =
                playerStatisticRepository.findTopCleanSheets(season, Positions.GOALKEEPER, LEADERBOARD_SIZE);
        List<PlayerSeasonTotal> defenders =
                playerStatisticRepository.findTopCleanSheets(season, Positions.DEFENDER, LEADERBOARD_SIZE);
        Set<Long> playerApiIds = Stream.of(scorers, assists, goalkeepers, defenders)
                .flatMap(List::stream)
                .map(PlayerSeasonTotal::playerApiId)
                .collect(Collectors.toSet());
        Map<Long, List<PlayerStatistic>> rows = playerApiIds.isEmpty() ? Map.of()
                : playerStatisticRepository.findSeasonRows(season, playerApiIds).stream()
                        .collect(Collectors.groupingBy(row -> row.getPlayer().getApiId()));
        TeamKits.Defaults kits = defaultKitsOf(rows);
        ShirtNumbers numbers = shirtNumbers(rows.keySet());
        boolean current = season.isCurrent();
        return new CompetitionLeaders(
                board(scorers, rows, PlayerStatistic::getGoals, kits, numbers, current),
                board(assists, rows, PlayerStatistic::getAssists, kits, numbers, current),
                board(goalkeepers, rows, PlayerStatistic::getCleanSheets, kits, numbers, current),
                board(defenders, rows, PlayerStatistic::getCleanSheets, kits, numbers, current));
    }

    List<PlayerCandidate> candidates(long leagueApiId, String search, SeasonMarketType market) {
        Optional<Season> previous = pickerHistory.previousOf(leagueApiId);
        List<Long> ranked = previous
                .map(season -> playerStatisticRepository.rankByPreviousSeason(leagueApiId, season.getId(),
                        SearchText.fold(search), positionFor(market), PickerHistory.metricFor(market, season),
                        PICKER_SIZE.max()))
                .orElseGet(() -> pickerRanking(leagueApiId, SearchText.fold(search), market, PICKER_SIZE).stream()
                        .map(PlayerSeasonTotal::playerApiId)
                        .toList());
        Set<Long> playerApiIds = Set.copyOf(ranked);
        Map<Long, List<PlayerStatistic>> rows = seasonRowsByPlayer(leagueApiId, playerApiIds);
        String previousLabel = previous.map(seasonLabels::of).orElse(null);
        Map<Long, PlayerCandidate.PastFigures> past = previous
                .map(season -> pickerHistory.playerFigures(season, playerApiIds))
                .orElse(Map.of());
        TeamKits.Defaults kits = defaultKitsOf(rows);
        ShirtNumbers numbers = shirtNumbers(playerApiIds);
        return ranked.stream()
                .map(playerApiId -> toCandidate(rows.get(playerApiId), previousLabel, past.get(playerApiId), kits,
                        numbers))
                .filter(Objects::nonNull)
                .toList();
    }

    private TeamKits.Defaults defaultKitsOf(Map<Long, List<PlayerStatistic>> rows) {
        List<PlayerStatistic> all = rows.values().stream().flatMap(List::stream).toList();
        return teamKits.defaultsOf(
                all.stream().map(row -> row.getTeam().getApiId()).collect(Collectors.toSet()),
                all.stream().map(row -> row.getSeason().getYear()).findFirst().orElse(null));
    }

    private ShirtNumbers shirtNumbers(Collection<Long> playerApiIds) {
        if (playerApiIds.isEmpty()) {
            return new ShirtNumbers(Map.of(), Map.of());
        }
        Map<Long, Map<Long, Integer>> squads = new HashMap<>();
        for (SquadMember member : squadMemberRepository.findWithTeamsByPlayerApiIdIn(playerApiIds)) {
            squads.computeIfAbsent(member.getPlayer().getApiId(), key -> new HashMap<>())
                    .put(member.getTeam().getApiId(), member.getShirtNumber());
        }
        Map<Long, Map<Long, Integer>> worn = new HashMap<>();
        for (PlayerLineupNumber row : lineupRepository.findShirtNumbersLatestFirst(playerApiIds)) {
            worn.computeIfAbsent(row.playerApiId(), key -> new HashMap<>())
                    .putIfAbsent(row.teamApiId(), row.shirtNumber());
        }
        return new ShirtNumbers(squads, worn);
    }

    private record ShirtNumbers(Map<Long, Map<Long, Integer>> squads, Map<Long, Map<Long, Integer>> worn) {

        Integer of(Player player, Long teamApiId) {
            Map<Long, Integer> squad = squads.getOrDefault(player.getApiId(), Map.of());
            if (teamApiId == null) {
                if (squad.isEmpty()) {
                    return player.getShirtNumber();
                }
                return squad.size() == 1 ? squad.values().iterator().next() : null;
            }
            Integer squadNumber = squad.get(teamApiId);
            if (squadNumber != null) {
                return squadNumber;
            }
            Integer wornNumber = worn.getOrDefault(player.getApiId(), Map.of()).get(teamApiId);
            if (wornNumber != null) {
                return wornNumber;
            }
            return squad.isEmpty() ? player.getShirtNumber() : null;
        }

        boolean inSquad(long playerApiId, long teamApiId) {
            return squads.getOrDefault(playerApiId, Map.of()).containsKey(teamApiId);
        }
    }

    private static String positionFor(SeasonMarketType market) {
        if (market == SeasonMarketType.MOST_CLEAN_SHEETS_GK) {
            return Positions.GOALKEEPER;
        }
        if (market == SeasonMarketType.MOST_CLEAN_SHEETS_DEF) {
            return Positions.DEFENDER;
        }
        return null;
    }

    private List<PlayerSeasonTotal> pickerRanking(long leagueApiId, String search, SeasonMarketType market,
                                                  Limit limit) {
        if (market == null) {
            return playerStatisticRepository.searchPlayers(leagueApiId, search, limit);
        }
        return switch (market) {
            case TOP_SCORER -> playerStatisticRepository.searchByGoals(leagueApiId, search, limit);
            case TOP_ASSISTS -> playerStatisticRepository.searchByAssists(leagueApiId, search, limit);
            case MOST_CLEAN_SHEETS_GK ->
                    playerStatisticRepository.searchByCleanSheets(leagueApiId, Positions.GOALKEEPER, search, limit);
            case MOST_CLEAN_SHEETS_DEF ->
                    playerStatisticRepository.searchByCleanSheets(leagueApiId, Positions.DEFENDER, search, limit);
            case COMPETITION_WINNER, RUNNER_UP, WORST_RELEGATED, LEAGUE_PHASE_WINNER, LEAGUE_PHASE_LAST ->
                    throw new IllegalArgumentException(market + " is a team market, so it has no player candidates");
        };
    }

    private Map<Long, List<PlayerStatistic>> seasonRowsByPlayer(long leagueApiId, Set<Long> playerApiIds) {
        if (playerApiIds.isEmpty()) {
            return Map.of();
        }
        return playerStatisticRepository.findCurrentSeasonRows(leagueApiId, playerApiIds).stream()
                .collect(Collectors.groupingBy(row -> row.getPlayer().getApiId()));
    }

    Map<Long, CandidateRef> refs(long leagueApiId, Collection<Long> playerApiIds) {
        if (playerApiIds.isEmpty()) {
            return Map.of();
        }
        Set<Long> ids = Set.copyOf(playerApiIds);
        Map<Long, List<PlayerStatistic>> rows = seasonRowsByPlayer(leagueApiId, ids);
        ShirtNumbers numbers = shirtNumbers(ids);
        TeamKits.Defaults kits = defaultKitsOf(rows);
        return playerRepository.findByApiIdIn(ids).stream()
                .collect(Collectors.toMap(
                        Player::getApiId,
                        player -> {
                            PlayerStatistic primary = displayRow(rows.get(player.getApiId()),
                                    row -> known(row.getGoals()) + known(row.getAssists()), numbers, true);
                            Long teamApiId = primary == null ? null : primary.getTeam().getApiId();
                            return new CandidateRef(player.getApiId(), player.getName(),
                                    personPhoto(player.getPhoto()), numbers.of(player, teamApiId),
                                    teamApiId == null ? null : kits.of(teamApiId, FixtureSide.HOME));
                        },
                        (first, second) -> first));
    }

    private PlayerCandidate toCandidate(List<PlayerStatistic> rows, String previousLabel,
                                               PlayerCandidate.PastFigures previous, TeamKits.Defaults kits,
                                               ShirtNumbers numbers) {
        PlayerStatistic primary = displayRow(rows, row -> known(row.getGoals()) + known(row.getAssists()), numbers,
                true);
        if (primary == null) {
            return null;
        }
        Player player = primary.getPlayer();
        long teamApiId = primary.getTeam().getApiId();
        return new PlayerCandidate(
                player.getApiId(),
                player.getName(),
                primary.getPosition() != null ? primary.getPosition() : player.getPosition(),
                numbers.of(player, teamApiId),
                personPhoto(player.getPhoto()),
                primary.getTeam().getApiId(),
                totalOrNull(rows, PlayerStatistic::getGoals),
                totalOrNull(rows, PlayerStatistic::getAssists),
                rows.stream().mapToInt(PlayerStatistic::getCleanSheets).sum(),
                seasonLabels.of(primary.getSeason()),
                previousLabel,
                previous,
                kits.of(teamApiId, FixtureSide.HOME));
    }

    private List<CompetitionLeaders.PlayerLeader> board(List<PlayerSeasonTotal> totals,
                                                               Map<Long, List<PlayerStatistic>> rowsByPlayer,
                                                               Function<PlayerStatistic, Integer> metric,
                                                               TeamKits.Defaults kits,
                                                               ShirtNumbers numbers,
                                                               boolean currentSeason) {
        return totals.stream()
                .map(total -> toLeader(total,
                        displayRow(rowsByPlayer.get(total.playerApiId()), metric, numbers, currentSeason), kits,
                        numbers))
                .filter(Objects::nonNull)
                .toList();
    }

    private CompetitionLeaders.PlayerLeader toLeader(PlayerSeasonTotal total, PlayerStatistic primary,
                                                     TeamKits.Defaults kits, ShirtNumbers numbers) {
        if (primary == null) {
            return null;
        }
        return new CompetitionLeaders.PlayerLeader(
                primary.getPlayer().getApiId(),
                primary.getPlayer().getName(),
                personPhoto(primary.getPlayer().getPhoto()),
                toTeamInfo(primary.getTeam()),
                total.total().intValue(),
                kits.of(primary.getTeam().getApiId(), FixtureSide.HOME),
                numbers.of(primary.getPlayer(), primary.getTeam().getApiId()));
    }

    private static PlayerStatistic displayRow(List<PlayerStatistic> rows, Function<PlayerStatistic, Integer> metric,
                                              ShirtNumbers numbers, boolean currentSeason) {
        if (rows == null || rows.isEmpty()) {
            return null;
        }
        if (!currentSeason) {
            return primaryRow(rows, metric);
        }
        List<PlayerStatistic> currentClub = rows.stream()
                .filter(row -> numbers.inSquad(row.getPlayer().getApiId(), row.getTeam().getApiId()))
                .toList();
        return primaryRow(currentClub.isEmpty() ? rows : currentClub, metric);
    }

    private static PlayerStatistic primaryRow(List<PlayerStatistic> rows, Function<PlayerStatistic, Integer> metric) {
        if (rows == null || rows.isEmpty()) {
            return null;
        }
        return rows.stream()
                .max(Comparator.<PlayerStatistic>comparingInt(row -> known(metric.apply(row)))
                        .thenComparingInt(row -> known(row.getMinutes())))
                .orElse(null);
    }

    private static Integer totalOrNull(List<PlayerStatistic> rows, Function<PlayerStatistic, Integer> metric) {
        List<Integer> reported = rows.stream().map(metric).filter(Objects::nonNull).toList();
        return reported.isEmpty() ? null : reported.stream().mapToInt(Integer::intValue).sum();
    }

    private static int known(Integer value) {
        return value == null ? 0 : value;
    }

    private TeamInfo toTeamInfo(Team team) {
        return new TeamInfo(team.getApiId(), team.getName(), team.getCode(), mediaUrls.resolve(team.getLogo()),
                team.getNational());
    }

    private String personPhoto(String url) {
        return personPhotos ? url : null;
    }
}
