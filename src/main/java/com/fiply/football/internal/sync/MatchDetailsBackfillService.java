package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.config.ApiFootballQuota;
import com.fiply.football.internal.client.dto.fixture.FixtureStatisticsDto;
import com.fiply.football.internal.client.dto.fixture.LineupDto;
import com.fiply.football.internal.client.exception.ApiFootballBackoffException;
import com.fiply.football.internal.client.exception.ApiFootballException;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.MissingFixtureDetails;
import com.fiply.football.internal.gateway.FixtureStatisticsApiClient;
import com.fiply.football.internal.gateway.LineupApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Limit;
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
public class MatchDetailsBackfillService {

    private static final Duration LEFT_TO_THE_LIVE_SYNC = Duration.ofDays(2);
    private static final int REQUESTS_PER_MATCH = 2;

    private final FootballSyncProperties properties;
    private final FixtureRepository fixtureRepository;
    private final FixtureStatisticsApiClient statisticsApiClient;
    private final FixtureStatisticsSyncWriter statisticsWriter;
    private final LineupApiClient lineupApiClient;
    private final LineupSyncWriter lineupWriter;
    private final ApiFootballQuota quota;
    private final Clock clock;

    @Value("${football.sync.match-details-backfill-batch:300}")
    private int batch;

    @Value("${football.sync.match-details-backfill-reserve:5000}")
    private int reserve;

    @Scheduled(fixedDelayString = "${football.sync.match-details-backfill-interval:PT6H}", initialDelayString = "PT20M")
    @SchedulerLock(name = "football.match-details-backfill", lockAtMostFor = "PT1H")
    public void backfillMatchDetails() {
        if (!properties.isEnabled() || batch < 1) {
            return;
        }
        int budget = Math.min(batch, spareRequests() / REQUESTS_PER_MATCH);
        if (budget < 1) {
            log.info("Match details backfill skipped: the day's quota is down to the {} requests kept for live play",
                    reserve);
            return;
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        List<MissingFixtureDetails> pending = fixtureRepository.findFinishedMissingDetails(
                FixtureStatus.FINISHED, now.minus(LEFT_TO_THE_LIVE_SYNC), Limit.of(budget));
        if (pending.isEmpty()) {
            return;
        }
        int done = 0;
        for (MissingFixtureDetails missing : pending) {
            if (spareRequests() < REQUESTS_PER_MATCH) {
                log.info("Match details backfill stopped at the quota reserve after {} matches", done);
                return;
            }
            try {
                backfill(missing);
                fixtureRepository.markDetailsBackfilled(missing.fixtureApiId(), now);
                done++;
            } catch (ApiFootballBackoffException e) {
                log.warn("Match details backfill stopped after {} matches: {}", done, e.getMessage());
                return;
            } catch (OptimisticLockingFailureException e) {
                log.warn("Match details backfill hit a concurrent update for fixture apiId={}, retrying on the next run",
                        missing.fixtureApiId());
            } catch (ApiFootballException | RestClientException e) {
                log.warn("Match details backfill failed for fixture apiId={}: {}", missing.fixtureApiId(), e.getMessage());
            }
        }
        log.info("Match details backfill looked up {} of {} finished matches missing statistics or line-ups",
                done, pending.size());
    }

    private void backfill(MissingFixtureDetails missing) {
        long apiId = missing.fixtureApiId();
        if (missing.statistics()) {
            List<FixtureStatisticsDto> statistics = statisticsApiClient.statisticsByFixture(apiId);
            if (!statistics.isEmpty()) {
                statisticsWriter.upsertStatistics(apiId, statistics);
            }
        }
        if (missing.lineups()) {
            List<LineupDto> lineups = lineupApiClient.lineupsByFixture(apiId);
            if (!lineups.isEmpty()) {
                lineupWriter.upsertLineups(apiId, lineups);
            }
        }
    }

    private int spareRequests() {
        return quota.latest()
                .map(ApiFootballQuota.Snapshot::dayRemaining)
                .map(remaining -> remaining - reserve)
                .orElse(batch * REQUESTS_PER_MATCH);
    }
}
