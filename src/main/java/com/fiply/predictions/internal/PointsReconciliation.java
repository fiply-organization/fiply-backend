package com.fiply.predictions.internal;

import com.fiply.predictions.internal.domain.UserPointsTotal;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.shared.events.UserPointsRecalculatedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(name = "predictions.points-reconciliation.enabled", havingValue = "true", matchIfMissing = true)
class PointsReconciliation {

    private static final int BATCH_SIZE = 200;
    private static final UUID BEFORE_EVERYONE = new UUID(0L, 0L);

    private final UserPredictionRepository repository;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionOperations transactions;
    private final Clock clock;

    @Scheduled(cron = "${predictions.points-reconciliation.cron:0 45 4 * * *}")
    @SchedulerLock(name = "predictions.points-reconciliation", lockAtMostFor = "PT1H")
    void republishEveryTotal() {
        UUID after = BEFORE_EVERYONE;
        int players = 0;
        List<UUID> batch = repository.findSettledPlayersAfter(after, Limit.of(BATCH_SIZE));
        while (!batch.isEmpty()) {
            List<UUID> current = batch;
            transactions.executeWithoutResult(status -> republish(current));
            players += current.size();
            after = current.getLast();
            batch = repository.findSettledPlayersAfter(after, Limit.of(BATCH_SIZE));
        }
        log.info("Republished the points total of {} players", players);
    }

    private void republish(List<UUID> players) {
        repository.lockPointsSettlement();
        Instant calculatedAt = Instant.now(clock);
        Map<UUID, Long> totals = repository.sumGlobalPointsByUserIds(players).stream()
                .collect(Collectors.toMap(UserPointsTotal::userId, UserPointsTotal::totalPoints));
        players.forEach(userId -> eventPublisher.publishEvent(new UserPointsRecalculatedEvent(
                userId, totals.getOrDefault(userId, 0L).intValue(), calculatedAt)));
    }
}
