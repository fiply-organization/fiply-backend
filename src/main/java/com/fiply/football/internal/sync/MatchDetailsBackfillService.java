package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.config.ApiFootballQuota;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.client.exception.ApiFootballBackoffException;
import com.fiply.football.internal.client.exception.ApiFootballException;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.MissingFixtureDetails;
import com.fiply.football.internal.gateway.FixtureApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
public class MatchDetailsBackfillService {

    private static final Duration LEFT_TO_THE_LIVE_SYNC = Duration.ofDays(2);

    private final FootballSyncProperties properties;
    private final FixtureRepository fixtureRepository;
    private final FixtureApiClient fixtureApiClient;
    private final FixtureStatisticsSyncWriter statisticsWriter;
    private final LineupSyncWriter lineupWriter;
    private final FixtureSyncWriter fixtureWriter;
    private final ApiFootballQuota quota;
    private final Clock clock;

    @Value("${football.sync.match-details-backfill-batch:300}")
    private int batch;

    @Value("${football.sync.match-details-backfill-reserve:5000}")
    private int reserve;

    @Scheduled(fixedDelayString = "${football.sync.match-details-backfill-interval:PT6H}", initialDelayString = "PT20M")
    @SchedulerLock(name = "football.match-details-backfill", lockAtMostFor = "PT1H")
    public void backfillMatchDetails() {
        backfillMatchDetails(defaultLimits());
    }

    public BackfillLimits defaultLimits() {
        return new BackfillLimits(batch, reserve);
    }

    public void backfillMatchDetails(BackfillLimits limits) {
        if (!properties.isEnabled() || limits.batch() < 1) {
            return;
        }
        int budget = Math.min(limits.batch(), spareRequests(limits) * FixtureApiClient.MAX_IDS_PER_REQUEST);
        if (budget < 1) {
            log.info("Match details backfill skipped: the day's quota is down to the {} requests kept for live play",
                    limits.reserve());
            return;
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        List<MissingFixtureDetails> pending = fixtureRepository.findFinishedMissingDetails(
                FixtureStatus.FINISHED, now.minus(LEFT_TO_THE_LIVE_SYNC), Limit.of(budget));
        if (pending.isEmpty()) {
            return;
        }
        int done = 0;
        for (List<MissingFixtureDetails> chunk : FixtureApiClient.inBatches(pending)) {
            if (spareRequests(limits) < 1) {
                log.info("Match details backfill stopped at the quota reserve after {} matches", done);
                return;
            }
            Map<Long, FixtureDto> fixtures;
            try {
                fixtures = fixtureApiClient.fixturesKeyedById(
                        chunk.stream().map(MissingFixtureDetails::fixtureApiId).toList());
            } catch (ApiFootballBackoffException e) {
                log.warn("Match details backfill stopped after {} matches: {}", done, e.getMessage());
                return;
            } catch (ApiFootballException | RestClientException e) {
                log.warn("Match details backfill failed for {} matches: {}", chunk.size(), e.getMessage());
                continue;
            }
            for (MissingFixtureDetails missing : chunk) {
                FixtureDto fixture = fixtures.get(missing.fixtureApiId());
                if (blockMissing(missing, fixture)) {
                    log.warn("Match details backfill got fixture apiId={} without its statistics or lineups block, "
                            + "leaving it for the next run", missing.fixtureApiId());
                    continue;
                }
                try {
                    backfill(missing, fixture);
                    fixtureRepository.markDetailsBackfilled(missing.fixtureApiId(), now);
                    done++;
                } catch (DataAccessException e) {
                    log.warn("Match details backfill could not save fixture apiId={}, leaving it for the next run: {}",
                            missing.fixtureApiId(), e.getMostSpecificCause().getMessage());
                }
            }
        }
        log.info("Match details backfill looked up {} of {} finished matches missing statistics or line-ups",
                done, pending.size());
    }

    private void backfill(MissingFixtureDetails missing, FixtureDto fixture) {
        if (fixture == null) {
            return;
        }
        long apiId = missing.fixtureApiId();
        if (missing.statistics() && hasAny(fixture.statistics())) {
            statisticsWriter.upsertStatistics(apiId, fixture.statistics());
        }
        if (missing.lineups() && hasAny(fixture.lineups())) {
            lineupWriter.upsertLineups(apiId, fixture.lineups());
        }
        if (hasAny(fixture.events())) {
            fixtureWriter.fillMissingEvents(apiId, fixture.events());
        }
    }

    private static boolean blockMissing(MissingFixtureDetails missing, FixtureDto fixture) {
        return fixture != null
                && ((missing.statistics() && fixture.statistics() == null)
                || (missing.lineups() && fixture.lineups() == null));
    }

    private static boolean hasAny(List<?> items) {
        return items != null && !items.isEmpty();
    }

    private int spareRequests(BackfillLimits limits) {
        return quota.latest()
                .map(ApiFootballQuota.Snapshot::dayRemaining)
                .map(remaining -> remaining - limits.reserve())
                .orElse(limits.batch());
    }
}
