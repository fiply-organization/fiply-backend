package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.dto.fixture.FixtureStatisticsDto;
import com.fiply.football.internal.client.exception.ApiFootballException;
import com.fiply.football.internal.client.exception.ApiFootballBackoffException;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.gateway.FixtureStatisticsApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class FixtureStatisticsSyncService {

    static final Duration JUST_FINISHED = Duration.ofMinutes(10);
    static final Duration REVISIT_AFTER = Duration.ofMinutes(60);

    private final FootballSyncProperties properties;
    private final FixtureRepository fixtureRepository;
    private final FixtureStatisticsApiClient statisticsApiClient;
    private final FixtureStatisticsSyncWriter writer;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${football.sync.statistics-interval:PT5M}", initialDelayString = "PT2M")
    @SchedulerLock(name = "football.fixture-statistics")
    public void syncStatistics() {
        if (!properties.isEnabled()) {
            return;
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        OffsetDateTime revisit = now.minus(REVISIT_AFTER);
        List<Long> candidates = fixtureRepository.findStatisticsCandidates(
                FixtureStatus.LIVE, FixtureStatus.FINISHED, now.minus(properties.livePollWindow()),
                now.minus(JUST_FINISHED), revisit.minus(JUST_FINISHED), revisit);
        for (Long fixtureApiId : candidates) {
            try {
                syncFixture(fixtureApiId);
            } catch (ApiFootballBackoffException e) {
                log.warn("Statistics sync aborted at fixture apiId={}: {}", fixtureApiId, e.getMessage());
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
