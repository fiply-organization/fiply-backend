package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.config.ApiFootballQuota;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.client.dto.fixture.LineupDto;
import com.fiply.football.internal.client.exception.ApiFootballBackoffException;
import com.fiply.football.internal.domain.CleanSheetBacklogEntry;
import com.fiply.football.internal.domain.CleanSheetBacklogRepository;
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
public class CleanSheetBackfillService {

    private final FootballSyncProperties properties;
    private final CleanSheetBacklogRepository backlogRepository;
    private final FixtureApiClient fixtureApiClient;
    private final CleanSheetBackfillWriter writer;
    private final ApiFootballQuota quota;

    @Value("${football.sync.clean-sheet-backfill-batch:300}")
    private int batch;

    @Value("${football.sync.clean-sheet-backfill-reserve:5000}")
    private int reserve;

    @Scheduled(cron = "${football.sync.clean-sheet-backfill-cron:0 50 4 * * *}")
    @SchedulerLock(name = "football.clean-sheet-backfill", lockAtMostFor = "PT1H")
    public void countPreviousSeasonCleanSheets() {
        countPreviousSeasonCleanSheets(defaultLimits());
    }

    public BackfillLimits defaultLimits() {
        return new BackfillLimits(batch, reserve);
    }

    public void countPreviousSeasonCleanSheets(BackfillLimits limits) {
        if (!properties.isEnabled() || limits.batch() < 1) {
            return;
        }
        int budget = Math.min(limits.batch(), spareRequests(limits) * FixtureApiClient.MAX_IDS_PER_REQUEST);
        if (budget < 1) {
            log.info("Clean sheet backfill skipped: the day's quota is down to the {} requests kept for live play",
                    limits.reserve());
            return;
        }
        List<CleanSheetBacklogEntry> pending = backlogRepository.findByCountedAtIsNullOrderById(Limit.of(budget));
        int counted = 0;
        for (List<CleanSheetBacklogEntry> chunk : FixtureApiClient.inBatches(pending)) {
            if (spareRequests(limits) < 1) {
                log.info("Clean sheet backfill stopped at the quota reserve after {} matches", counted);
                break;
            }
            Map<Long, FixtureDto> fixtures;
            try {
                fixtures = fixtureApiClient.fixturesKeyedById(
                        chunk.stream().map(CleanSheetBacklogEntry::getFixtureApiId).toList());
            } catch (ApiFootballBackoffException e) {
                log.warn("Clean sheet backfill stopped after {} matches: {}", counted, e.getMessage());
                break;
            } catch (RuntimeException e) {
                log.warn("Clean sheet backfill failed for {} matches: {}", chunk.size(), e.getMessage());
                chunk.forEach(entry -> writer.failed(entry.getId(), e.getMessage()));
                continue;
            }
            for (CleanSheetBacklogEntry entry : chunk) {
                FixtureDto fixture = fixtures.get(entry.getFixtureApiId());
                if (fixture != null && fixture.lineups() == null) {
                    log.warn("Clean sheet backfill got fixture apiId={} without its lineups block, leaving it for tomorrow",
                            entry.getFixtureApiId());
                    continue;
                }
                try {
                    writer.count(entry.getId(), lineupsOf(fixture));
                    counted++;
                } catch (RuntimeException e) {
                    log.error("Clean sheet backfill failed for fixture apiId={}", entry.getFixtureApiId(), e);
                    writer.failed(entry.getId(), e.getClass().getSimpleName());
                }
            }
        }
        if (!pending.isEmpty()) {
            log.info("Clean sheet backfill processed {} of {} queued matches", counted, pending.size());
        }
    }

    private static List<LineupDto> lineupsOf(FixtureDto fixture) {
        return fixture == null || fixture.lineups() == null ? List.of() : fixture.lineups();
    }

    private int spareRequests(BackfillLimits limits) {
        return quota.latest()
                .map(ApiFootballQuota.Snapshot::dayRemaining)
                .map(remaining -> remaining - limits.reserve())
                .orElse(limits.batch());
    }
}
