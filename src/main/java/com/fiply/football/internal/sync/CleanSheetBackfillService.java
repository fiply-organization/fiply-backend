package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.config.ApiFootballQuota;
import com.fiply.football.internal.client.dto.fixture.LineupDto;
import com.fiply.football.internal.client.exception.ApiFootballBackoffException;
import com.fiply.football.internal.client.exception.ApiFootballException;
import com.fiply.football.internal.domain.CleanSheetBacklogEntry;
import com.fiply.football.internal.domain.CleanSheetBacklogRepository;
import com.fiply.football.internal.gateway.LineupApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class CleanSheetBackfillService {

    private final FootballSyncProperties properties;
    private final CleanSheetBacklogRepository backlogRepository;
    private final LineupApiClient lineupApiClient;
    private final CleanSheetBackfillWriter writer;
    private final ApiFootballQuota quota;

    @Value("${football.sync.clean-sheet-backfill-batch:300}")
    private int batch;

    @Value("${football.sync.clean-sheet-backfill-reserve:5000}")
    private int reserve;

    @Scheduled(cron = "${football.sync.clean-sheet-backfill-cron:0 50 4 * * *}")
    @SchedulerLock(name = "football.clean-sheet-backfill", lockAtMostFor = "PT1H")
    public void countPreviousSeasonCleanSheets() {
        if (!properties.isEnabled() || batch < 1) {
            return;
        }
        int budget = Math.min(batch, spareRequests());
        if (budget < 1) {
            log.info("Clean sheet backfill skipped: the day's quota is down to the {} requests kept for live play",
                    reserve);
            return;
        }
        List<CleanSheetBacklogEntry> pending = backlogRepository.findByCountedAtIsNullOrderById(Limit.of(budget));
        int counted = 0;
        for (CleanSheetBacklogEntry entry : pending) {
            if (spareRequests() < 1) {
                log.info("Clean sheet backfill stopped at the quota reserve after {} matches", counted);
                break;
            }
            try {
                List<LineupDto> lineups = lineupApiClient.lineupsByFixture(entry.getFixtureApiId());
                writer.count(entry.getId(), lineups);
                counted++;
            } catch (ApiFootballBackoffException e) {
                log.warn("Clean sheet backfill stopped after {} matches: {}", counted, e.getMessage());
                break;
            } catch (ApiFootballException | RestClientException e) {
                log.warn("Clean sheet backfill failed for fixture apiId={}: {}", entry.getFixtureApiId(), e.getMessage());
                writer.failed(entry.getId(), e.getMessage());
            }
        }
        if (!pending.isEmpty()) {
            log.info("Clean sheet backfill processed {} of {} queued matches", counted, pending.size());
        }
    }

    private int spareRequests() {
        return quota.latest()
                .map(ApiFootballQuota.Snapshot::dayRemaining)
                .map(remaining -> remaining - reserve)
                .orElse(batch);
    }
}
