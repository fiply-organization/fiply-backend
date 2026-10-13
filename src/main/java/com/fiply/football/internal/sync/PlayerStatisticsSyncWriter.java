package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.dto.common.LeagueRef;
import com.fiply.football.internal.client.dto.player.PlayerStatisticsDto;
import com.fiply.football.internal.domain.FixtureLineupRepository;
import com.fiply.football.internal.domain.PlayerCleanSheetRow;
import com.fiply.football.internal.domain.Player;
import com.fiply.football.internal.domain.PlayerRepository;
import com.fiply.football.internal.domain.PlayerStatistic;
import com.fiply.football.internal.domain.PlayerStatisticRepository;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SquadMember;
import com.fiply.football.internal.domain.SquadMemberRepository;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.domain.TeamRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
class PlayerStatisticsSyncWriter {

    private final PlayerStatisticRepository statisticRepository;
    private final PlayerRepository playerRepository;
    private final SquadMemberRepository squadMemberRepository;
    private final TeamRepository teamRepository;
    private final FixtureLineupRepository lineupRepository;

    @Transactional
    public void upsertPlayerStatistics(long leagueApiId, Season season, List<PlayerStatisticsDto> dtos) {
        for (PlayerStatisticsDto dto : dtos) {
            if (dto.player() == null || dto.player().id() == null || dto.statistics() == null) {
                continue;
            }
            for (PlayerStatisticsDto.Statistics statistics : dto.statistics()) {
                if (belongsToAnotherCompetition(statistics, leagueApiId, season.getYear())) {
                    log.debug("Player statistics row for player apiId={} skipped, it belongs to league apiId={} season={}",
                            dto.player().id(),
                            statistics.league() == null ? null : statistics.league().id(),
                            statistics.league() == null ? null : statistics.league().season());
                    continue;
                }
                upsertRow(season, dto.player(), statistics);
            }
        }
    }

    private static boolean belongsToAnotherCompetition(PlayerStatisticsDto.Statistics statistics,
                                                       long leagueApiId, Integer seasonYear) {
        LeagueRef league = statistics == null ? null : statistics.league();
        if (league == null) {
            return false;
        }
        boolean otherLeague = league.id() != null && league.id() != leagueApiId;
        boolean otherSeason = league.season() != null && !league.season().equals(seasonYear);
        return otherLeague || otherSeason;
    }

    @Transactional
    public void recalculateCleanSheets(Season season) {
        Map<PlayerAtTeam, Long> byPlayerAtTeam = lineupRepository.countCleanSheets(season, FixtureStatus.FINISHED)
                .stream()
                .collect(Collectors.toMap(
                        row -> new PlayerAtTeam(row.playerApiId(), row.teamApiId()),
                        PlayerCleanSheetRow::cleanSheets,
                        Long::sum));
        statisticRepository.findBySeason(season).forEach(row -> row.applyCleanSheets(byPlayerAtTeam
                .getOrDefault(new PlayerAtTeam(row.getPlayer().getApiId(), row.getTeam().getApiId()), 0L)
                .intValue()));
    }

    private record PlayerAtTeam(Long playerApiId, Long teamApiId) {
    }

    private void upsertRow(Season season, PlayerStatisticsDto.Player playerDto, PlayerStatisticsDto.Statistics statistics) {
        if (statistics == null || statistics.team() == null || statistics.team().id() == null) {
            return;
        }
        Optional<Team> team = teamRepository.findByApiId(statistics.team().id());
        if (team.isEmpty()) {
            log.warn("Player statistics row skipped, team apiId={} is not synced yet", statistics.team().id());
            return;
        }
        Player player = resolvePlayer(playerDto, statistics, team.get());
        PlayerStatistic row = statisticRepository.findBySeasonAndTeamAndPlayer(season, team.get(), player)
                .orElseGet(() -> statisticRepository.save(PlayerStatistic.fromApi(season, team.get(), player)));
        row.updateFromApi(
                games(statistics, PlayerStatisticsDto.Statistics.Games::appearences),
                games(statistics, PlayerStatisticsDto.Statistics.Games::lineups),
                games(statistics, PlayerStatisticsDto.Statistics.Games::minutes),
                statistics.games() == null ? null : statistics.games().position(),
                goals(statistics, PlayerStatisticsDto.Statistics.Goals::total),
                goals(statistics, PlayerStatisticsDto.Statistics.Goals::assists),
                goals(statistics, PlayerStatisticsDto.Statistics.Goals::conceded),
                goals(statistics, PlayerStatisticsDto.Statistics.Goals::saves),
                cards(statistics, PlayerStatisticsDto.Statistics.Cards::yellow),
                cards(statistics, PlayerStatisticsDto.Statistics.Cards::red));
    }

    private Player resolvePlayer(PlayerStatisticsDto.Player playerDto, PlayerStatisticsDto.Statistics statistics, Team team) {
        String position = statistics.games() == null ? null : statistics.games().position();
        Integer number = statistics.games() == null ? null : statistics.games().number();
        return playerRepository.findByApiId(playerDto.id())
                .orElseGet(() -> {
                    Player created = playerRepository.save(
                            Player.fromApi(playerDto.id(), playerDto.name(), position, number, playerDto.photo(), team));
                    squadMemberRepository.save(SquadMember.of(team, created, number));
                    return created;
                });
    }

    private static Integer games(PlayerStatisticsDto.Statistics statistics,
                                 Function<PlayerStatisticsDto.Statistics.Games, Integer> getter) {
        return statistics.games() == null ? null : getter.apply(statistics.games());
    }

    private static Integer goals(PlayerStatisticsDto.Statistics statistics,
                                 Function<PlayerStatisticsDto.Statistics.Goals, Integer> getter) {
        return statistics.goals() == null ? null : getter.apply(statistics.goals());
    }

    private static Integer cards(PlayerStatisticsDto.Statistics statistics,
                                 Function<PlayerStatisticsDto.Statistics.Cards, Integer> getter) {
        return statistics.cards() == null ? null : getter.apply(statistics.cards());
    }
}
