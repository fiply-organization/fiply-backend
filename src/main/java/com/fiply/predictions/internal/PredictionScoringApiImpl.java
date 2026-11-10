package com.fiply.predictions.internal;

import com.fiply.predictions.BetOutcome;
import com.fiply.predictions.OpenMatchBets;
import com.fiply.predictions.PredictionScoringApi;
import com.fiply.predictions.PredictionToScore;
import com.fiply.predictions.internal.domain.PredictionResult;
import com.fiply.predictions.internal.domain.ScoredPrediction;
import com.fiply.predictions.internal.domain.UserPointsTotal;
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
import java.util.ArrayList;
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

    private static final int UPDATE_CHUNK = 1000;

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
        Map<Score, List<UUID>> toWrite = new LinkedHashMap<>();

        for (ScoredPrediction prediction : repository.findScoresByFixtureApiId(fixtureApiId)) {
            BetOutcome outcome = byPredictionId.get(prediction.id());
            if (outcome == null) {
                continue;
            }
            accumulate(pointsPerUser, allVoided, prediction.userId(), outcome);
            if (alreadyScored(prediction, outcome)) {
                continue;
            }
            toWrite.computeIfAbsent(Score.of(outcome), score -> new ArrayList<>()).add(prediction.id());
            changedUsers.add(prediction.userId());
        }
        if (changedUsers.isEmpty()) {
            return;
        }
        write(toWrite, OffsetDateTime.now(clock));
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

    private void write(Map<Score, List<UUID>> toWrite, OffsetDateTime settledAt) {
        toWrite.forEach((score, ids) -> {
            for (int from = 0; from < ids.size(); from += UPDATE_CHUNK) {
                repository.applyScoring(ids.subList(from, Math.min(ids.size(), from + UPDATE_CHUNK)),
                        score.outcome(), toResult(score.outcome()), score.globalPoints(), score.maxPoints(),
                        settledAt);
            }
        });
    }

    private static boolean alreadyScored(ScoredPrediction prediction, BetOutcome outcome) {
        return prediction.outcome() == outcome.outcome()
                && prediction.globalPoints() == outcome.globalPoints()
                && prediction.maxPoints() == outcome.maxPoints();
    }

    private record Score(PredictionOutcome outcome, int globalPoints, int maxPoints) {

        static Score of(BetOutcome outcome) {
            return new Score(outcome.outcome(), outcome.globalPoints(), outcome.maxPoints());
        }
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
