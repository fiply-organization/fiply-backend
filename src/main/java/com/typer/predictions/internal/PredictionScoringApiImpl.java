package com.typer.predictions.internal;

import com.typer.predictions.BetOutcome;
import com.typer.predictions.PredictionScoringApi;
import com.typer.predictions.PredictionToScore;
import com.typer.predictions.internal.domain.PredictionResult;
import com.typer.predictions.internal.domain.UserPrediction;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.shared.events.UserPointsRecalculatedEvent;
import com.typer.shared.game.PredictionOutcome;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
class PredictionScoringApiImpl implements PredictionScoringApi {

    private final UserPredictionRepository repository;
    private final ApplicationEventPublisher eventPublisher;
    private final PredictionNotifier notifier;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<PredictionToScore> findMatchPredictions(long fixtureApiId) {
        return repository.findByFixtureApiId(fixtureApiId).stream()
                .map(prediction -> new PredictionToScore(
                        prediction.getId(),
                        prediction.getUserId(),
                        prediction.getBetType(),
                        prediction.getPredictedHomeGoals(),
                        prediction.getPredictedAwayGoals(),
                        prediction.getPredictedPlayerApiId(),
                        prediction.getPredictedCardsBucket()))
                .toList();
    }

    @Override
    @Transactional
    public void applyOutcomes(long fixtureApiId, List<BetOutcome> outcomes) {
        Map<UUID, BetOutcome> byPredictionId = outcomes.stream()
                .collect(Collectors.toMap(BetOutcome::predictionId, Function.identity()));
        Set<UUID> affectedUsers = new LinkedHashSet<>();
        for (UserPrediction prediction : repository.findByFixtureApiId(fixtureApiId)) {
            BetOutcome outcome = byPredictionId.get(prediction.getId());
            if (outcome == null) {
                continue;
            }
            prediction.applyScoring(outcome.outcome(), toResult(outcome.outcome()), outcome.globalPoints());
            affectedUsers.add(prediction.getUserId());
        }
        Instant calculatedAt = Instant.now(clock);
        for (UUID userId : affectedUsers) {
            eventPublisher.publishEvent(new UserPointsRecalculatedEvent(
                    userId, repository.sumGlobalPointsByUserId(userId), calculatedAt));
        }
        notifier.settled(fixtureApiId, pointsPerUser(fixtureApiId, affectedUsers));
    }

    private Map<UUID, Integer> pointsPerUser(long fixtureApiId, Set<UUID> affectedUsers) {
        Map<UUID, Integer> points = new LinkedHashMap<>();
        for (UserPrediction prediction : repository.findByFixtureApiId(fixtureApiId)) {
            if (affectedUsers.contains(prediction.getUserId())) {
                points.merge(prediction.getUserId(), prediction.getGlobalPoints(), Integer::sum);
            }
        }
        return points;
    }

    private static PredictionResult toResult(PredictionOutcome outcome) {
        return switch (outcome) {
            case VOID -> PredictionResult.VOID;
            case MISS -> PredictionResult.LOST;
            case EXACT_HIT, WINNER_HIT, HIT -> PredictionResult.WON;
        };
    }
}
