package com.typer.football.internal.sync;

import com.typer.football.FixtureStatus;
import com.typer.football.internal.client.exception.ApiFootballException;
import com.typer.football.internal.client.exception.ApiFootballRateLimitException;
import com.typer.football.internal.domain.FixturePredictionRepository;
import com.typer.football.internal.domain.FixtureRepository;
import com.typer.football.internal.gateway.PredictionApiClient;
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
public class FixturePredictionSyncService {

    private static final Duration LOOKAHEAD = Duration.ofHours(24);
    private static final Set<FixtureStatus> PENDING_STATUSES = Set.of(FixtureStatus.UPCOMING);

    private final FootballSyncProperties properties;
    private final FixtureRepository fixtureRepository;
    private final FixturePredictionRepository predictionRepository;
    private final PredictionApiClient predictionApiClient;
    private final FixturePredictionSyncWriter writer;

    @Scheduled(fixedDelayString = "${football.sync.predictions-interval:PT30M}", initialDelayString = "PT3M")
    public void syncPredictions() {
        if (!properties.isEnabled()) {
            return;
        }
        OffsetDateTime now = OffsetDateTime.now();
        List<Long> candidates = fixtureRepository.findApiIdsKickingOffBetween(now, now.plus(LOOKAHEAD), PENDING_STATUSES);
        if (candidates.isEmpty()) {
            return;
        }
        Set<Long> alreadySynced = new HashSet<>(predictionRepository.findSyncedFixtureApiIds(candidates));
        for (Long fixtureApiId : candidates) {
            if (alreadySynced.contains(fixtureApiId)) {
                continue;
            }
            try {
                predictionApiClient.predictionByFixture(fixtureApiId)
                        .ifPresent(dto -> writer.upsertPrediction(fixtureApiId, dto));
            } catch (ApiFootballRateLimitException e) {
                log.warn("Prediction sync aborted due to rate limit at fixture apiId={}", fixtureApiId);
                return;
            } catch (OptimisticLockingFailureException e) {
                log.warn("Prediction sync hit a concurrent update for fixture apiId={}, retrying on the next run", fixtureApiId);
            } catch (ApiFootballException | RestClientException e) {
                log.error("Prediction sync failed for fixture apiId={}", fixtureApiId, e);
            }
        }
    }
}
