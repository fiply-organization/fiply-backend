package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.gateway.FixtureApiClient;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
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
            boolean goOn = SyncSteps.attempt("Statistics sync", "fixtures " + batch,
                    () -> fixtureApiClient.fixturesByIds(batch).forEach(this::syncFixture));
            if (!goOn) {
                return;
            }
        }
    }

    private void syncFixture(FixtureDto dto) {
        if (dto.fixture() == null || dto.fixture().id() == null
                || dto.statistics() == null || dto.statistics().isEmpty()) {
            return;
        }
        long fixtureApiId = dto.fixture().id();
        SyncSteps.apply("Statistics sync", "fixture apiId=" + fixtureApiId,
                () -> writer.upsertStatistics(fixtureApiId, dto.statistics()));
    }
}
