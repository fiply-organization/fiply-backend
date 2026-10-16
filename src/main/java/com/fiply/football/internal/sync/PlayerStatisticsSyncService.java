package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.dto.player.PlayerStatisticsDto;
import com.fiply.football.internal.domain.PlayerStatisticRepository;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonRepository;
import com.fiply.football.internal.gateway.PlayerStatisticsApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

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
    private final PlayerStatisticRepository playerStatisticRepository;
    private final SeasonProgress seasonProgress;

    @Scheduled(cron = "${football.sync.player-statistics-cron:0 30 4 * * *}")
    @SchedulerLock(name = "football.player-statistics", lockAtMostFor = "PT1H")
    public void syncPlayerStatistics() {
        LeagueSweep.run(properties, "Player statistics sync", this::syncLeague);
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
        if (seasonProgress.concluded(season.get()) && playerStatisticRepository.existsBySeason(season.get())) {
            log.debug("League apiId={} season {} is over and its player statistics are stored, skipping",
                    leagueApiId, season.get().getYear());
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
