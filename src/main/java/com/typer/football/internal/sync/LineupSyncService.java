package com.typer.football.internal.sync;

import com.typer.football.FixtureStatus;
import com.typer.football.internal.client.dto.fixture.LineupDto;
import com.typer.football.internal.client.exception.ApiFootballException;
import com.typer.football.internal.client.exception.ApiFootballRateLimitException;
import com.typer.football.internal.domain.FixtureLineupRepository;
import com.typer.football.internal.domain.FixtureRepository;
import com.typer.football.internal.gateway.LineupApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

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

    @Scheduled(fixedDelayString = "${football.sync.lineups-interval:PT5M}", initialDelayString = "PT90S")
    public void syncLineups() {
        if (!properties.isEnabled()) {
            return;
        }
        OffsetDateTime now = OffsetDateTime.now();
        List<Long> candidates = fixtureRepository.findApiIdsKickingOffBetween(
                now.minus(AVAILABLE_BEFORE_KICKOFF), now.plus(AVAILABLE_BEFORE_KICKOFF), PENDING_STATUSES);
        if (candidates.isEmpty()) {
            return;
        }
        Set<Long> alreadySynced = new HashSet<>(lineupRepository.findSyncedFixtureApiIds(candidates));
        for (Long fixtureApiId : candidates) {
            if (alreadySynced.contains(fixtureApiId)) {
                continue;
            }
            try {
                syncFixture(fixtureApiId);
            } catch (ApiFootballRateLimitException e) {
                log.warn("Lineup sync aborted due to rate limit at fixture apiId={}", fixtureApiId);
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
