package com.typer.football.internal.sync;

import com.typer.football.FixtureStatus;
import com.typer.football.internal.client.dto.player.PlayerStatisticsDto;
import com.typer.football.internal.domain.FixtureLineupRepository;
import com.typer.football.internal.domain.PlayerCleanSheetRow;
import com.typer.football.internal.domain.Player;
import com.typer.football.internal.domain.PlayerRepository;
import com.typer.football.internal.domain.PlayerStatistic;
import com.typer.football.internal.domain.PlayerStatisticRepository;
import com.typer.football.internal.domain.Season;
import com.typer.football.internal.domain.Team;
import com.typer.football.internal.domain.TeamRepository;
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
    private final TeamRepository teamRepository;
    private final FixtureLineupRepository lineupRepository;

    @Transactional
    public void upsertPlayerStatistics(Season season, List<PlayerStatisticsDto> dtos) {
        for (PlayerStatisticsDto dto : dtos) {
            if (dto.player() == null || dto.player().id() == null || dto.statistics() == null) {
                continue;
            }
            for (PlayerStatisticsDto.Statistics statistics : dto.statistics()) {
                upsertRow(season, dto.player(), statistics);
            }
        }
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
                .orElseGet(() -> playerRepository.save(
                        Player.fromApi(playerDto.id(), playerDto.name(), position, number, playerDto.photo(), team)));
    }

    private static int value(Integer raw) {
        return raw == null ? 0 : raw;
    }

    private static int games(PlayerStatisticsDto.Statistics statistics,
                             Function<PlayerStatisticsDto.Statistics.Games, Integer> getter) {
        return statistics.games() == null ? 0 : value(getter.apply(statistics.games()));
    }

    private static int goals(PlayerStatisticsDto.Statistics statistics,
                             Function<PlayerStatisticsDto.Statistics.Goals, Integer> getter) {
        return statistics.goals() == null ? 0 : value(getter.apply(statistics.goals()));
    }

    private static int cards(PlayerStatisticsDto.Statistics statistics,
                             Function<PlayerStatisticsDto.Statistics.Cards, Integer> getter) {
        return statistics.cards() == null ? 0 : value(getter.apply(statistics.cards()));
    }
}
