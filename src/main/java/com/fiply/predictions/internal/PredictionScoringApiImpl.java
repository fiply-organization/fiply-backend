package com.fiply.predictions.internal;

import com.fiply.predictions.BetOutcome;
import com.fiply.predictions.OpenMatchBets;
import com.fiply.predictions.PredictionScoringApi;
import com.fiply.predictions.PredictionToScore;
import com.fiply.predictions.internal.domain.PredictionResult;
import com.fiply.predictions.internal.domain.UserPointsTotal;
import com.fiply.predictions.internal.domain.UserPrediction;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.shared.events.UserPointsRecalculatedEvent;
import com.fiply.shared.game.PredictionOutcome;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<OpenMatchBets> openMatchBetsKickedOffBefore(Instant kickoffBefore, int limit) {
        return repository.findOpenMatchBets(kickoffBefore.atOffset(ZoneOffset.UTC), Limit.of(limit));
    }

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
        repository.lockPointsSettlement();
        Map<UUID, BetOutcome> byPredictionId = outcomes.stream()
                .collect(Collectors.toMap(BetOutcome::predictionId, Function.identity()));
        Set<UUID> changedUsers = new LinkedHashSet<>();
        Map<UUID, Integer> pointsPerUser = new LinkedHashMap<>();
        Map<UUID, Boolean> allVoided = new LinkedHashMap<>();
        OffsetDateTime settledAt = OffsetDateTime.now(clock);

        for (UserPrediction prediction : repository.findByFixtureApiId(fixtureApiId)) {
            BetOutcome outcome = byPredictionId.get(prediction.getId());
            if (outcome == null) {
                continue;
            }
            if (alreadyScored(prediction, outcome)) {
                accumulate(pointsPerUser, allVoided, prediction.getUserId(), outcome);
                continue;
            }
            prediction.applyScoring(outcome.outcome(), toResult(outcome.outcome()), outcome.globalPoints(),
                    outcome.maxPoints(), settledAt);
            changedUsers.add(prediction.getUserId());
            accumulate(pointsPerUser, allVoided, prediction.getUserId(), outcome);
        }
        if (changedUsers.isEmpty()) {
            return;
        }
        Instant calculatedAt = Instant.now(clock);
        Map<UUID, Long> totals = repository.sumGlobalPointsByUserIds(changedUsers).stream()
                .collect(Collectors.toMap(UserPointsTotal::userId, UserPointsTotal::totalPoints));
        for (UUID userId : changedUsers) {
            eventPublisher.publishEvent(new UserPointsRecalculatedEvent(
                    userId, totals.getOrDefault(userId, 0L).intValue(), calculatedAt));
        }
        Map<UUID, FixtureSettled.Settlement> settlements = new LinkedHashMap<>();
        changedUsers.forEach(userId -> settlements.put(userId, new FixtureSettled.Settlement(
                pointsPerUser.getOrDefault(userId, 0), allVoided.getOrDefault(userId, false))));
        eventPublisher.publishEvent(new FixtureSettled(fixtureApiId, settlements));
    }

    private static boolean alreadyScored(UserPrediction prediction, BetOutcome outcome) {
        return prediction.getOutcome() == outcome.outcome()
                && prediction.getGlobalPoints() == outcome.globalPoints()
                && prediction.getMaxPoints() == outcome.maxPoints();
    }

    private static void accumulate(Map<UUID, Integer> pointsPerUser, Map<UUID, Boolean> allVoided,
                                   UUID userId, BetOutcome outcome) {
        pointsPerUser.merge(userId, outcome.globalPoints(), Integer::sum);
        boolean voided = outcome.outcome() == PredictionOutcome.VOID;
        allVoided.merge(userId, voided, Boolean::logicalAnd);
    }

    private static PredictionResult toResult(PredictionOutcome outcome) {
        return switch (outcome) {
            case VOID -> PredictionResult.VOID;
            case MISS -> PredictionResult.LOST;
            case EXACT_HIT, WINNER_HIT, HIT -> PredictionResult.WON;
        };
    }
}
