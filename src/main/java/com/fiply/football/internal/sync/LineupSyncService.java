package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.client.exception.ApiFootballBackoffException;
import com.fiply.football.internal.client.exception.ApiFootballException;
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
public class LineupSyncService {

    static final Duration AVAILABLE_BEFORE_KICKOFF = Duration.ofHours(1);

    private static final Set<FixtureStatus> PENDING_STATUSES = Set.of(FixtureStatus.UPCOMING, FixtureStatus.LIVE);

    private final FootballSyncProperties properties;
    private final FixtureRepository fixtureRepository;
    private final FixtureLineupRepository lineupRepository;
    private final FixtureApiClient fixtureApiClient;
    private final LineupSyncWriter writer;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${football.sync.lineups-interval:PT5M}", initialDelayString = "PT90S")
    @SchedulerLock(name = "football.lineups")
    public void syncLineups() {
        if (!properties.isEnabled()) {
            return;
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        List<Long> candidates = fixtureRepository.findLineupCandidates(
                now.minus(AVAILABLE_BEFORE_KICKOFF), now.plus(AVAILABLE_BEFORE_KICKOFF), PENDING_STATUSES);
        if (candidates.isEmpty()) {
            return;
        }
        Set<Long> alreadySynced = new HashSet<>(lineupRepository.findSyncedFixtureApiIds(candidates));
        sync(candidates.stream().filter(apiId -> !alreadySynced.contains(apiId)).toList());
    }

    @Scheduled(fixedDelayString = "${football.sync.lineup-backfill-interval:PT6H}", initialDelayString = "PT4M")
    @SchedulerLock(name = "football.lineup-backfill")
    public void backfillMissedLineups() {
        if (!properties.isEnabled()) {
            return;
        }
        List<Long> missed = fixtureRepository.findFinishedWithoutLineups(
                FixtureStatus.FINISHED,
                OffsetDateTime.now(clock).minus(properties.lineupBackfillWindow()),
                Limit.of(properties.lineupBackfillBatch()));
        if (missed.isEmpty()) {
            return;
        }
        log.info("Backfilling line-ups for {} finished fixtures that never got one", missed.size());
        sync(missed);
    }

    private void sync(List<Long> fixtureApiIds) {
        for (List<Long> batch : FixtureApiClient.inBatches(fixtureApiIds)) {
            List<FixtureDto> fixtures;
            try {
                fixtures = fixtureApiClient.fixturesByIds(batch);
            } catch (ApiFootballBackoffException e) {
                log.warn("Lineup sync aborted at fixtures {}: {}", batch, e.getMessage());
                return;
            } catch (ApiFootballException | RestClientException e) {
                log.error("Lineup sync failed for fixtures {}", batch, e);
                continue;
            }
            fixtures.forEach(this::syncFixture);
        }
    }

    private void syncFixture(FixtureDto dto) {
        if (dto.fixture() == null || dto.fixture().id() == null || dto.lineups() == null || dto.lineups().isEmpty()) {
            return;
        }
        long fixtureApiId = dto.fixture().id();
        try {
            writer.upsertLineups(fixtureApiId, dto.lineups());
            log.info("Lineup sync completed for fixture apiId={} teams={}", fixtureApiId, dto.lineups().size());
        } catch (OptimisticLockingFailureException e) {
            log.warn("Lineup sync hit a concurrent update for fixture apiId={}, retrying on the next run", fixtureApiId);
        }
    }
}
