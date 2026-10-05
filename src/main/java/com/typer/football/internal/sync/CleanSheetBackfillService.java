package com.typer.football.internal.sync;

import com.typer.football.internal.client.dto.fixture.LineupDto;
import com.typer.football.internal.client.exception.ApiFootballBackoffException;
import com.typer.football.internal.client.exception.ApiFootballException;
import com.typer.football.internal.domain.CleanSheetBacklogEntry;
import com.typer.football.internal.domain.CleanSheetBacklogRepository;
import com.typer.football.internal.gateway.LineupApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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

    @Value("${football.sync.clean-sheet-backfill-batch:300}")
    private int batch;

    @Scheduled(cron = "${football.sync.clean-sheet-backfill-cron:0 50 4 * * *}")
    public void countPreviousSeasonCleanSheets() {
        if (!properties.isEnabled() || batch < 1) {
            return;
        }
        List<CleanSheetBacklogEntry> pending = backlogRepository.findByCountedAtIsNullOrderById(Limit.of(batch));
        int counted = 0;
        for (CleanSheetBacklogEntry entry : pending) {
            try {
                List<LineupDto> lineups = lineupApiClient.lineupsByFixture(entry.getFixtureApiId());
                writer.count(entry.getId(), lineups);
                counted++;
            } catch (ApiFootballBackoffException e) {
                log.warn("Clean sheet backfill stopped after {} matches: {}", counted, e.getMessage());
                break;
            } catch (ApiFootballException | RestClientException e) {
                log.error("Clean sheet backfill failed for fixture apiId={}, retrying on the next run",
                        entry.getFixtureApiId(), e);
            }
        }
        if (!pending.isEmpty()) {
            log.info("Clean sheet backfill counted {} of {} queued matches", counted, pending.size());
        }
    }
}
