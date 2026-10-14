package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.dto.fixture.LineupDto;
import com.fiply.football.internal.client.exception.ApiFootballBackoffException;
import com.fiply.football.internal.client.exception.ApiFootballException;
import com.fiply.football.internal.domain.FixtureLineupRepository;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.gateway.LineupApiClient;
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
    private final LineupApiClient lineupApiClient;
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
        for (Long fixtureApiId : fixtureApiIds) {
            try {
                syncFixture(fixtureApiId);
            } catch (ApiFootballBackoffException e) {
                log.warn("Lineup sync aborted at fixture apiId={}: {}", fixtureApiId, e.getMessage());
                return;
            } catch (OptimisticLockingFailureException e) {
                log.warn("Lineup sync hit a concurrent update for fixture apiId={}, retrying on the next run", fixtureApiId);
            } catch (ApiFootballException | RestClientException e) {
                log.error("Lineup sync failed for fixture apiId={}", fixtureApiId, e);
            }
        }
    }

    private void syncFixture(long fixtureApiId) {
        List<LineupDto> lineups = lineupApiClient.lineupsByFixture(fixtureApiId);
        if (lineups.isEmpty()) {
            return;
        }
        writer.upsertLineups(fixtureApiId, lineups);
        log.info("Lineup sync completed for fixture apiId={} teams={}", fixtureApiId, lineups.size());
    }
}
