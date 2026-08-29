package com.typer.football.internal.sync;

import com.typer.football.FixtureStatus;
import com.typer.football.internal.client.dto.fixture.FixtureStatisticsDto;
import com.typer.football.internal.client.exception.ApiFootballException;
import com.typer.football.internal.client.exception.ApiFootballRateLimitException;
import com.typer.football.internal.domain.FixtureRepository;
import com.typer.football.internal.gateway.FixtureStatisticsApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class FixtureStatisticsSyncService {

    private static final Duration FINAL_SWEEP_WINDOW = Duration.ofHours(2);

    private final FootballSyncProperties properties;
    private final FixtureRepository fixtureRepository;
    private final FixtureStatisticsApiClient statisticsApiClient;
    private final FixtureStatisticsSyncWriter writer;

    @Scheduled(fixedDelayString = "${football.sync.statistics-interval:PT5M}", initialDelayString = "PT2M")
    public void syncStatistics() {
        if (!properties.isEnabled()) {
            return;
        }
        OffsetDateTime now = OffsetDateTime.now();
        List<Long> candidates = fixtureRepository.findStatisticsCandidates(
                FixtureStatus.LIVE, FixtureStatus.FINISHED, now.minus(FINAL_SWEEP_WINDOW),
                now.minus(properties.livePollWindow()));
        for (Long fixtureApiId : candidates) {
            try {
                syncFixture(fixtureApiId);
            } catch (ApiFootballRateLimitException e) {
                log.warn("Statistics sync aborted due to rate limit at fixture apiId={}", fixtureApiId);
                return;
            } catch (OptimisticLockingFailureException e) {
                log.warn("Statistics sync hit a concurrent update for fixture apiId={}, retrying on the next run", fixtureApiId);
            } catch (ApiFootballException | RestClientException e) {
                log.error("Statistics sync failed for fixture apiId={}", fixtureApiId, e);
            }
        }
    }

    private void syncFixture(long fixtureApiId) {
        List<FixtureStatisticsDto> statistics = statisticsApiClient.statisticsByFixture(fixtureApiId);
        if (statistics.isEmpty()) {
            return;
        }
        writer.upsertStatistics(fixtureApiId, statistics);
    }
}
