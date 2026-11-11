package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.domain.FixturePredictionRepository;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.gateway.PredictionApiClient;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class FixturePredictionSyncService {

    static final Duration LOOKAHEAD = Duration.ofDays(7);
    static final Duration REFRESH_AFTER = Duration.ofHours(12);
    private static final Set<FixtureStatus> PENDING_STATUSES = Set.of(FixtureStatus.UPCOMING);

    private final FootballSyncProperties properties;
    private final FixtureRepository fixtureRepository;
    private final FixturePredictionRepository predictionRepository;
    private final PredictionApiClient predictionApiClient;
    private final FixturePredictionSyncWriter writer;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${football.sync.predictions-interval:PT30M}", initialDelayString = "PT3M")
    @SchedulerLock(name = "football.fixture-predictions")
    public void syncPredictions() {
        if (!properties.isEnabled()) {
            return;
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        List<Long> candidates = fixtureRepository.findPredictionCandidates(now, now.plus(LOOKAHEAD), PENDING_STATUSES);
        if (candidates.isEmpty()) {
            return;
        }
        Set<Long> fresh = new HashSet<>(predictionRepository.findFreshFixtureApiIds(candidates, now.minus(REFRESH_AFTER)));
        for (Long fixtureApiId : candidates) {
            if (fresh.contains(fixtureApiId)) {
                continue;
            }
            boolean goOn = SyncSteps.attempt("Prediction sync", "fixture apiId=" + fixtureApiId, () ->
                    predictionApiClient.predictionByFixture(fixtureApiId).ifPresentOrElse(
                            dto -> writer.upsertPrediction(fixtureApiId, dto, now),
                            () -> writer.markUnavailable(fixtureApiId, now)));
            if (!goOn) {
                return;
            }
        }
    }
}
