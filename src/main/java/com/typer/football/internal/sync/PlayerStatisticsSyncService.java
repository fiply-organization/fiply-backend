package com.typer.football.internal.sync;

import com.typer.football.internal.client.dto.player.PlayerStatisticsDto;
import com.typer.football.internal.client.exception.ApiFootballException;
import com.typer.football.internal.client.exception.ApiFootballRateLimitException;
import com.typer.football.internal.domain.Season;
import com.typer.football.internal.domain.SeasonRepository;
import com.typer.football.internal.gateway.PlayerStatisticsApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
@Slf4j
public class PlayerStatisticsSyncService {

    private final FootballSyncProperties properties;
    private final SeasonRepository seasonRepository;
    private final PlayerStatisticsApiClient playerStatisticsApiClient;
    private final PlayerStatisticsSyncWriter writer;

    @Scheduled(cron = "${football.sync.player-statistics-cron:0 30 4 * * *}")
    public void syncPlayerStatistics() {
        if (!properties.isEnabled()) {
            return;
        }
        for (Long leagueApiId : properties.leagueApiIds()) {
            try {
                syncLeague(leagueApiId);
            } catch (ApiFootballRateLimitException e) {
                log.warn("Player statistics sync aborted due to rate limit at league apiId={}", leagueApiId);
                return;
            } catch (OptimisticLockingFailureException e) {
                log.warn("Player statistics sync hit a concurrent update for league apiId={}, retrying on the next run", leagueApiId);
            } catch (ApiFootballException | RestClientException e) {
                log.error("Player statistics sync failed for league apiId={}", leagueApiId, e);
            }
        }
    }

    private void syncLeague(long leagueApiId) {
        Optional<Season> season = seasonRepository.findByLeague_ApiIdAndCurrentTrue(leagueApiId);
        if (season.isEmpty()) {
            log.warn("League apiId={} has no current season, skipping player statistics sync", leagueApiId);
            return;
        }
        List<PlayerStatisticsDto> players =
                playerStatisticsApiClient.playersByLeagueSeason(leagueApiId, season.get().getYear());
        if (players.isEmpty()) {
            return;
        }
        writer.upsertPlayerStatistics(season.get(), players);
        writer.recalculateCleanSheets(season.get());
        log.info("Player statistics sync completed for league apiId={} players={}", leagueApiId, players.size());
    }
}
