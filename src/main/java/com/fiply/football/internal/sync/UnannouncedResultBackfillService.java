package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.config.ApiFootballQuota;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.client.exception.ApiFootballBackoffException;
import com.fiply.football.internal.client.exception.ApiFootballException;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.gateway.FixtureApiClient;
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
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class UnannouncedResultBackfillService {

    private static final Duration LEFT_TO_THE_WINDOW_SYNC = Duration.ofDays(2);
    private static final int IDS_PER_REQUEST = 20;

    private final FootballSyncProperties properties;
    private final FixtureRepository fixtureRepository;
    private final FixtureApiClient fixtureApiClient;
    private final FixtureSyncWriter writer;
    private final ApiFootballQuota quota;
    private final Clock clock;

    @Value("${football.sync.result-backfill-batch:300}")
    private int batch;

    @Value("${football.sync.result-backfill-reserve:5000}")
    private int reserve;

    @Scheduled(fixedDelayString = "${football.sync.result-backfill-interval:PT6H}", initialDelayString = "PT10M")
    @SchedulerLock(name = "football.result-backfill", lockAtMostFor = "PT1H")
    public void backfillUnannouncedResults() {
        backfillUnannouncedResults(defaultLimits());
    }

    public BackfillLimits defaultLimits() {
        return new BackfillLimits(batch, reserve);
    }

    public void backfillUnannouncedResults(BackfillLimits limits) {
        if (!properties.isEnabled() || limits.batch() < 1) {
            return;
        }
        int budget = Math.min(limits.batch(), spareRequests(limits));
        if (budget < 1) {
            log.info("Result backfill skipped: the day's quota is down to the {} requests kept for live play", limits.reserve());
            return;
        }
        List<Fixture> pending = fixtureRepository.findFinishedNeverAnnounced(
                FixtureStatus.FINISHED, OffsetDateTime.now(clock).minus(LEFT_TO_THE_WINDOW_SYNC), Limit.of(budget));
        if (pending.isEmpty()) {
            return;
        }
        int done = 0;
        try {
            for (int from = 0; from < pending.size(); from += IDS_PER_REQUEST) {
                List<Fixture> chunk = pending.subList(from, Math.min(from + IDS_PER_REQUEST, pending.size()));
                Map<Long, FixtureDto> fetched = fetch(chunk);
                for (Fixture fixture : chunk) {
                    if (spareRequests(limits) < 1) {
                        log.info("Result backfill stopped at the quota reserve after {} matches", done);
                        return;
                    }
                    if (backfill(fixture, fetched.get(fixture.getApiId()))) {
                        done++;
                    }
                }
            }
        } catch (ApiFootballBackoffException e) {
            log.warn("Result backfill stopped after {} matches: {}", done, e.getMessage());
            return;
        }
        log.info("Result backfill closed {} of {} finished matches that were never announced", done, pending.size());
    }

    private Map<Long, FixtureDto> fetch(List<Fixture> chunk) {
        try {
            return fixtureApiClient.fixturesByIds(chunk.stream().map(Fixture::getApiId).toList()).stream()
                    .filter(dto -> !unusable(dto))
                    .collect(Collectors.toMap(dto -> dto.fixture().id(), Function.identity(), (first, second) -> first));
        } catch (ApiFootballBackoffException e) {
            throw e;
        } catch (ApiFootballException | RestClientException e) {
            log.warn("Result backfill could not fetch {} fixtures: {}", chunk.size(), e.getMessage());
            return Map.of();
        }
    }

    private boolean backfill(Fixture fixture, FixtureDto dto) {
        long apiId = fixture.getApiId();
        if (dto == null) {
            return false;
        }
        try {
            switch (FixtureStatus.fromShort(dto.fixture().status().shortStatus())) {
                case FINISHED -> writer.applyFinished(dto, fixtureApiClient.eventsByFixture(apiId), fixture.getKickoffAt());
                case CANCELLED -> writer.applyCancelled(dto);
                default -> writer.upsertSchedule(dto);
            }
            return true;
        } catch (OptimisticLockingFailureException e) {
            log.warn("Result backfill hit a concurrent update for fixture apiId={}, retrying on the next run", apiId);
        } catch (ApiFootballBackoffException e) {
            throw e;
        } catch (ApiFootballException | RestClientException e) {
            log.warn("Result backfill failed for fixture apiId={}: {}", apiId, e.getMessage());
        }
        return false;
    }

    private static boolean unusable(FixtureDto dto) {
        return dto.fixture() == null || dto.fixture().id() == null
                || dto.fixture().status() == null || dto.fixture().status().shortStatus() == null;
    }

    private int spareRequests(BackfillLimits limits) {
        return quota.latest()
                .map(ApiFootballQuota.Snapshot::dayRemaining)
                .map(remaining -> remaining - limits.reserve())
                .orElse(limits.batch());
    }
}
