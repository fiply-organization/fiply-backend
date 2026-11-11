package com.fiply.predictions.internal;

import com.fiply.predictions.internal.domain.PendingSeason;
import com.fiply.predictions.internal.domain.PredictionResult;
import com.fiply.predictions.internal.domain.SeasonMarketResult;
import com.fiply.predictions.internal.domain.SeasonMarketResultRepository;
import com.fiply.predictions.internal.domain.SeasonMarketVoid;
import com.fiply.predictions.internal.domain.SeasonMarketVoidRepository;
import com.fiply.predictions.internal.domain.UserPrediction;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.predictions.internal.domain.UserPointsTotal;
import com.fiply.predictions.internal.port.CompetitionPort;
import com.fiply.predictions.internal.port.GroupContextPort;
import com.fiply.shared.events.UserPointsRecalculatedEvent;
import com.fiply.shared.game.PredictionOutcome;
import com.fiply.shared.game.SeasonMarketType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.Period;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class SeasonMarketResolver {

    static final Period NO_WINNER_GRACE = Period.ofDays(30);

    private final UserPredictionRepository predictionRepository;
    private final SeasonMarketResultRepository resultRepository;
    private final SeasonMarketVoidRepository voidRepository;
    private final CompetitionPort competitionPort;
    private final GroupContextPort groupContextPort;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionOperations transactions;
    private final Clock clock;

    public int resolveSettledSeasons() {
        int resolved = 0;
        for (PendingSeason pending : predictionRepository.findSeasonsAwaitingSettlement()) {
            try {
                Integer settled = transactions.execute(
                        status -> resolveSeason(pending.leagueApiId(), pending.seasonYear()));
                resolved += settled == null ? 0 : settled;
            } catch (RuntimeException e) {
                log.error("Settling season markets of {}/{} failed, the other seasons go on",
                        pending.leagueApiId(), pending.seasonYear(), e);
            }
        }
        return resolved;
    }

    @Transactional
    public int resolveSeason(long leagueApiId, int seasonYear) {
        Optional<CompetitionPort.SeasonOutcomeView> outcome =
                competitionPort.finishedSeasonOutcome(leagueApiId, seasonYear);
        if (outcome.isEmpty()) {
            return 0;
        }
        Map<SeasonMarketType, Set<Long>> winners = outcome.get().winners();
        boolean voidUnresolved = LocalDate.now(clock).isAfter(outcome.get().lastMatchDay().plus(NO_WINNER_GRACE));
        if (winners.isEmpty() && !voidUnresolved) {
            log.warn("Season {}/{} has ended but carries no data to settle its markets", leagueApiId, seasonYear);
            return 0;
        }
        OffsetDateTime resolvedAt = OffsetDateTime.now(clock);
        Set<SeasonMarketType> corrected = new LinkedHashSet<>();
        winners.forEach((type, winnerApiIds) -> {
            if (storeResult(leagueApiId, seasonYear, type, winnerApiIds, resolvedAt)) {
                corrected.add(type);
            }
        });
        if (!winners.isEmpty()) {
            voidRepository.deleteSettled(leagueApiId, seasonYear, winners.keySet());
        }
        if (voidUnresolved) {
            markVoided(leagueApiId, seasonYear, winners.keySet(), resolvedAt);
        }

        boolean decidedByFinal = outcome.get().decidedByFinal();
        Set<UUID> affectedUsers = new LinkedHashSet<>();
        int settled = 0;
        for (UserPrediction prediction : predictionRepository.findByLeagueApiIdAndSeasonYear(leagueApiId, seasonYear)) {
            Set<Long> winnerApiIds = winners.get(prediction.getMarketType());
            if (winnerApiIds == null) {
                if (voidUnresolved && prediction.getResult() == PredictionResult.PENDING) {
                    prediction.applyScoring(PredictionOutcome.VOID, PredictionResult.VOID, 0, 0, resolvedAt);
                    affectedUsers.add(prediction.getUserId());
                    settled++;
                }
                continue;
            }
            if (prediction.getResult() != PredictionResult.PENDING
                    && !corrected.contains(prediction.getMarketType())) {
                continue;
            }
            boolean hit = winnerApiIds.contains(pickedId(prediction));
            int pointsForHit = groupContextPort.seasonMarketPoints(prediction.getMarketType(), decidedByFinal);
            prediction.applyScoring(
                    hit ? PredictionOutcome.HIT : PredictionOutcome.MISS,
                    hit ? PredictionResult.WON : PredictionResult.LOST,
                    hit ? pointsForHit : 0,
                    pointsForHit,
                    resolvedAt);
            affectedUsers.add(prediction.getUserId());
            settled++;
        }
        publishPoints(affectedUsers);
        return settled;
    }

    private void markVoided(long leagueApiId, int seasonYear, Set<SeasonMarketType> settled,
                            OffsetDateTime voidedAt) {
        Set<SeasonMarketType> voided = voidRepository.findByLeagueApiIdAndSeasonYear(leagueApiId, seasonYear).stream()
                .map(SeasonMarketVoid::getMarketType)
                .collect(Collectors.toSet());
        for (SeasonMarketType type : SeasonMarketType.values()) {
            if (!settled.contains(type) && !voided.contains(type)) {
                voidRepository.save(SeasonMarketVoid.of(leagueApiId, seasonYear, type, voidedAt));
            }
        }
    }

    private boolean storeResult(long leagueApiId, int seasonYear, SeasonMarketType type, Set<Long> winnerApiIds,
                                OffsetDateTime resolvedAt) {
        List<SeasonMarketResult> stored =
                resultRepository.findByLeagueApiIdAndSeasonYearAndMarketTypeOrderById(leagueApiId, seasonYear, type);
        Set<Long> storedWinners = stored.stream()
                .map(SeasonMarketResult::winnerApiId)
                .collect(Collectors.toSet());
        if (storedWinners.equals(winnerApiIds)) {
            return false;
        }
        if (!stored.isEmpty()) {
            resultRepository.deleteAll(stored);
            resultRepository.flush();
        }
        boolean team = type.candidate() == SeasonMarketType.Candidate.TEAM;
        winnerApiIds.forEach(winnerApiId -> resultRepository.save(team
                ? SeasonMarketResult.team(leagueApiId, seasonYear, type, winnerApiId, resolvedAt)
                : SeasonMarketResult.player(leagueApiId, seasonYear, type, winnerApiId, resolvedAt)));
        return true;
    }

    private void publishPoints(Set<UUID> affectedUsers) {
        if (affectedUsers.isEmpty()) {
            return;
        }
        predictionRepository.lockPointsSettlement();
        Instant calculatedAt = Instant.now(clock);
        Map<UUID, Long> totals = predictionRepository.sumGlobalPointsByUserIds(affectedUsers).stream()
                .collect(Collectors.toMap(UserPointsTotal::userId, UserPointsTotal::totalPoints));
        for (UUID userId : affectedUsers) {
            eventPublisher.publishEvent(new UserPointsRecalculatedEvent(
                    userId, totals.getOrDefault(userId, 0L).intValue(), calculatedAt));
        }
    }

    private static Long pickedId(UserPrediction prediction) {
        return prediction.getPredictedTeamApiId() != null
                ? prediction.getPredictedTeamApiId()
                : prediction.getPredictedPlayerApiId();
    }
}
