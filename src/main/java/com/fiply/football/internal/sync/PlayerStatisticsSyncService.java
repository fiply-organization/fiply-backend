package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.dto.player.PlayerStatisticsDto;
import com.fiply.football.internal.client.exception.ApiFootballException;
import com.fiply.football.internal.client.exception.ApiFootballBackoffException;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonRepository;
import com.fiply.football.internal.gateway.PlayerStatisticsApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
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
    @SchedulerLock(name = "football.player-statistics", lockAtMostFor = "PT1H")
    public void syncPlayerStatistics() {
        if (!properties.isEnabled()) {
            return;
        }
        for (Long leagueApiId : properties.leagueApiIds()) {
            try {
                syncLeague(leagueApiId);
            } catch (ApiFootballBackoffException e) {
                log.warn("Player statistics sync aborted at league apiId={}: {}", leagueApiId, e.getMessage());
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
        if (!season.get().isCoversPlayers()) {
            log.debug("League apiId={} declares no player coverage, skipping", leagueApiId);
            return;
        }
        List<PlayerStatisticsDto> players =
                playerStatisticsApiClient.playersByLeagueSeason(leagueApiId, season.get().getYear());
        if (players.isEmpty()) {
            return;
        }
        writer.upsertPlayerStatistics(leagueApiId, season.get(), players);
        writer.recalculateCleanSheets(season.get());
        log.info("Player statistics sync completed for league apiId={} players={}", leagueApiId, players.size());
    }
}
