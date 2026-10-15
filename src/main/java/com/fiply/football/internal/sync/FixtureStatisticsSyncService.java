package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.client.exception.ApiFootballException;
import com.fiply.football.internal.client.exception.ApiFootballBackoffException;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.gateway.FixtureApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class FixtureStatisticsSyncService {

    static final Duration JUST_FINISHED = Duration.ofMinutes(10);
    static final Duration REVISIT_AFTER = Duration.ofMinutes(60);

    private final FootballSyncProperties properties;
    private final FixtureRepository fixtureRepository;
    private final FixtureApiClient fixtureApiClient;
    private final FixtureStatisticsSyncWriter writer;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${football.sync.statistics-interval:PT5M}", initialDelayString = "PT2M")
    @SchedulerLock(name = "football.fixture-statistics")
    public void syncStatistics() {
        if (!properties.isEnabled()) {
            return;
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        OffsetDateTime revisit = now.minus(REVISIT_AFTER);
        List<Long> candidates = fixtureRepository.findStatisticsCandidates(
                FixtureStatus.FINISHED, now.minus(JUST_FINISHED), revisit.minus(JUST_FINISHED), revisit);
        for (List<Long> batch : FixtureApiClient.inBatches(candidates)) {
            List<FixtureDto> fixtures;
            try {
                fixtures = fixtureApiClient.fixturesByIds(batch);
            } catch (ApiFootballBackoffException e) {
                log.warn("Statistics sync aborted at fixtures {}: {}", batch, e.getMessage());
                return;
            } catch (ApiFootballException | RestClientException e) {
                log.error("Statistics sync failed for fixtures {}", batch, e);
                continue;
            }
            fixtures.forEach(this::syncFixture);
        }
    }

    private void syncFixture(FixtureDto dto) {
        if (dto.fixture() == null || dto.fixture().id() == null
                || dto.statistics() == null || dto.statistics().isEmpty()) {
            return;
        }
        long fixtureApiId = dto.fixture().id();
        try {
            writer.upsertStatistics(fixtureApiId, dto.statistics());
        } catch (OptimisticLockingFailureException e) {
            log.warn("Statistics sync hit a concurrent update for fixture apiId={}, retrying on the next run", fixtureApiId);
        }
    }
}
