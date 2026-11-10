package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.config.ApiFootballQuota;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.client.exception.ApiFootballBackoffException;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.gateway.FixtureApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
public class LineupKitBackfillService {

    private final FootballSyncProperties properties;
    private final FixtureRepository fixtureRepository;
    private final FixtureApiClient fixtureApiClient;
    private final LineupSyncWriter lineupWriter;
    private final ApiFootballQuota quota;

    @Value("${football.sync.kit-backfill-batch:2000}")
    private int batch;

    @Value("${football.sync.kit-backfill-reserve:5000}")
    private int reserve;

    @Scheduled(fixedDelayString = "${football.sync.kit-backfill-interval:PT6H}", initialDelayString = "PT5M")
    @SchedulerLock(name = "football.kit-backfill", lockAtMostFor = "PT1H")
    public void backfillKits() {
        backfillKits(defaultLimits());
    }

    public BackfillLimits defaultLimits() {
        return new BackfillLimits(batch, reserve);
    }

    public void backfillKits(BackfillLimits limits) {
        if (!properties.isEnabled() || limits.batch() < 1) {
            return;
        }
        int budget = Math.min(limits.batch(), spareRequests(limits) * FixtureApiClient.MAX_IDS_PER_REQUEST);
        if (budget < 1) {
            log.info("Kit backfill skipped: the day's quota is down to the {} requests kept for live play", limits.reserve());
            return;
        }
        List<Long> pending = fixtureRepository.findWithUncheckedKits(FixtureStatus.FINISHED, Limit.of(budget));
        if (pending.isEmpty()) {
            return;
        }
        int done = 0;
        for (List<Long> chunk : FixtureApiClient.inBatches(pending)) {
            if (spareRequests(limits) < 1) {
                log.info("Kit backfill stopped at the quota reserve after {} matches", done);
                return;
            }
            Map<Long, FixtureDto> fixtures;
            try {
                fixtures = fixtureApiClient.fixturesKeyedById(chunk);
            } catch (ApiFootballBackoffException e) {
                log.warn("Kit backfill stopped after {} matches: {}", done, e.getMessage());
                return;
            } catch (RuntimeException e) {
                log.warn("Kit backfill failed for {} matches: {}", chunk.size(), e.getMessage());
                continue;
            }
            for (Long fixtureApiId : chunk) {
                FixtureDto fixture = fixtures.get(fixtureApiId);
                if (fixture != null && fixture.lineups() == null) {
                    log.warn("Kit backfill got fixture apiId={} without its lineups block, leaving it for the next run",
                            fixtureApiId);
                    continue;
                }
                try {
                    lineupWriter.recordKits(fixtureApiId, fixture == null ? List.of() : fixture.lineups());
                    done++;
                } catch (RuntimeException e) {
                    log.error("Kit backfill failed for fixture apiId={}", fixtureApiId, e);
                }
            }
        }
        log.info("Kit backfill looked up {} of {} matches whose line-ups had no kit colours yet", done, pending.size());
    }

    private int spareRequests(BackfillLimits limits) {
        return quota.latest()
                .map(ApiFootballQuota.Snapshot::dayRemaining)
                .map(remaining -> remaining - limits.reserve())
                .orElse(limits.batch());
    }
}
