package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.client.exception.ApiFootballException;
import com.fiply.football.internal.client.exception.ApiFootballBackoffException;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureLineupRepository;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.gateway.FixtureApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
@RequiredArgsConstructor
@Slf4j
public class LiveFixtureSyncService {

    private static final Duration ABANDONED_GRACE = Duration.ofDays(3);

    private final FootballSyncProperties properties;
    private final FixtureApiClient fixtureApiClient;
    private final FixtureRepository fixtureRepository;
    private final FixtureSyncWriter writer;
    private final FixtureLineupRepository lineupRepository;
    private final LineupSyncWriter lineupWriter;
    private final FixtureStatisticsSyncWriter statisticsWriter;
    private final Clock clock;

    @Scheduled(fixedDelayString = "PT60S", initialDelayString = "PT20S",
            scheduler = FootballSyncConfig.LIVE_POLL_SCHEDULER)
    @SchedulerLock(name = "football.live-fixtures", lockAtMostFor = "PT2M")
    public void syncLiveFixtures() {
        if (!properties.isEnabled()) {
            return;
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        poll(fixtureRepository.findLivePollCandidates(FixtureStatus.LIVE, FixtureStatus.UPCOMING, now,
                now.minus(properties.livePollWindow())), now);
    }

    @Scheduled(fixedDelayString = "${football.sync.stale-sweep-interval:PT6H}", initialDelayString = "PT5M")
    @SchedulerLock(name = "football.stale-sweep")
    public void sweepStaleFixtures() {
        if (!properties.isEnabled()) {
            return;
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        voidLongAbandoned(now);
        List<Fixture> stale = fixtureRepository.findStaleUnsettled(FixtureStatus.LIVE, FixtureStatus.UPCOMING,
                now.minus(properties.livePollWindow()), Limit.of(FixtureApiClient.MAX_IDS_PER_REQUEST));
        if (stale.isEmpty()) {
            return;
        }
        log.info("Sweeping {} fixtures still unsettled past the live poll window", stale.size());
        poll(stale, now);
    }

    private void voidLongAbandoned(OffsetDateTime now) {
        for (Fixture abandoned : fixtureRepository.findByStatusAndKickoffAtBefore(
                FixtureStatus.ABANDONED, now.minus(ABANDONED_GRACE))) {
            try {
                writer.voidAbandoned(abandoned.getApiId());
            } catch (OptimisticLockingFailureException e) {
                log.warn("Abandoned fixture apiId={} changed while being voided, retrying on the next run",
                        abandoned.getApiId());
            }
        }
    }

    private void poll(List<Fixture> candidates, OffsetDateTime now) {
        List<Long> candidateApiIds = candidates.stream()
                .map(Fixture::getApiId)
                .toList();
        if (candidateApiIds.isEmpty()) {
            return;
        }
        for (List<Long> batch : FixtureApiClient.inBatches(candidateApiIds)) {
            try {
                Set<Long> withLineups = new HashSet<>(lineupRepository.findSyncedFixtureApiIds(batch));
                Set<Long> withoutKit = new HashSet<>(lineupRepository.findFixtureApiIdsWithoutKit(batch));
                applyBatch(fixtureApiClient.fixturesByIds(batch), withLineups, withoutKit, now);
            } catch (ApiFootballBackoffException e) {
                log.warn("Live fixture sync aborted: {}", e.getMessage());
                return;
            } catch (ApiFootballException | RestClientException e) {
                log.error("Live fixture sync failed for fixtures {}", batch, e);
            }
        }
    }

    private void applyBatch(List<FixtureDto> dtos, Set<Long> withLineups, Set<Long> withoutKit, OffsetDateTime now) {
        for (FixtureDto dto : dtos) {
            if (dto.fixture() == null || dto.fixture().id() == null
                    || dto.fixture().status() == null || dto.fixture().status().shortStatus() == null) {
                continue;
            }
            long apiId = dto.fixture().id();
            FixtureStatus status = FixtureStatus.fromShort(dto.fixture().status().shortStatus());
            try {
                switch (status) {
                    case FINISHED -> writer.applyFinished(dto, fixtureApiClient.eventsByFixture(apiId), now);
                    case CANCELLED -> writer.applyCancelled(dto);
                    default -> writer.upsertFixture(dto);
                }
                if (status != FixtureStatus.CANCELLED) {
                    applyDetails(apiId, dto, withLineups.contains(apiId), withoutKit.contains(apiId));
                }
            } catch (OptimisticLockingFailureException e) {
                log.warn("Live fixture apply hit a concurrent update for fixture apiId={}, retrying on the next run", apiId);
            } catch (ApiFootballBackoffException e) {
                throw e;
            } catch (ApiFootballException | RestClientException e) {
                log.error("Live fixture apply failed for fixture apiId={}", apiId, e);
            }
        }
    }

    private void applyDetails(long apiId, FixtureDto dto, boolean lineupsStored, boolean kitMissing) {
        boolean lineupsSent = dto.lineups() != null && !dto.lineups().isEmpty();
        if (!lineupsStored && lineupsSent) {
            lineupWriter.upsertLineups(apiId, dto.lineups());
        } else if (kitMissing && lineupsSent) {
            lineupWriter.recordKits(apiId, dto.lineups());
        }
        if (dto.statistics() != null && !dto.statistics().isEmpty()) {
            statisticsWriter.upsertStatistics(apiId, dto.statistics());
        }
    }
}
