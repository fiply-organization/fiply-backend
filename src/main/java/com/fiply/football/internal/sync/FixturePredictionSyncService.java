package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.exception.ApiFootballException;
import com.fiply.football.internal.client.exception.ApiFootballBackoffException;
import com.fiply.football.internal.domain.FixturePredictionRepository;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.gateway.PredictionApiClient;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
@RequiredArgsConstructor
@Slf4j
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
            try {
                predictionApiClient.predictionByFixture(fixtureApiId)
                        .ifPresent(dto -> writer.upsertPrediction(fixtureApiId, dto, now));
            } catch (ApiFootballBackoffException e) {
                log.warn("Prediction sync aborted at fixture apiId={}: {}", fixtureApiId, e.getMessage());
                return;
            } catch (OptimisticLockingFailureException e) {
                log.warn("Prediction sync hit a concurrent update for fixture apiId={}, retrying on the next run", fixtureApiId);
            } catch (ApiFootballException | RestClientException e) {
                log.error("Prediction sync failed for fixture apiId={}", fixtureApiId, e);
            }
        }
    }
}
