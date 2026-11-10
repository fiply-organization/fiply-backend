package com.fiply.users.internal;

import com.fiply.IntegrationTest;
import com.fiply.users.internal.domain.Language;
import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.domain.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class PointsWatermarkIntegrationTest {

    private static final OffsetDateTime NOON = OffsetDateTime.parse("2026-08-01T12:00:00Z");

    @Autowired
    UserRepository userRepository;

    @Autowired
    TransactionTemplate transactionTemplate;

    private UUID freshUser() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User user = User.provision("points" + suffix, "points" + suffix + "@example.com", Language.EN);
        return transactionTemplate.execute(status -> userRepository.save(user)).getId();
    }

    @Test
    void firstEventSetsBothThePointsAndTheWatermark() {
        UUID userId = freshUser();

        Integer updated = transactionTemplate.execute(status ->
                userRepository.applyPointsIfNewer(userId, 15, NOON));

        assertThat(updated).isEqualTo(1);
        User stored = transactionTemplate.execute(status -> userRepository.findById(userId).orElseThrow());
        assertThat(stored.getPoints()).isEqualTo(15);
        assertThat(stored.getPointsCalculatedAt()).isEqualTo(NOON);
    }

    @Test
    void anOlderEventIsRejectedByTheStatementItself() {
        UUID userId = freshUser();
        transactionTemplate.executeWithoutResult(status -> userRepository.applyPointsIfNewer(userId, 42, NOON));

        Integer updated = transactionTemplate.execute(status ->
                userRepository.applyPointsIfNewer(userId, 5, NOON.minusHours(1)));

        assertThat(updated).isZero();
        assertThat(pointsOf(userId)).isEqualTo(42);
    }

    @Test
    void replayingTheSameEventIsANoOp() {
        UUID userId = freshUser();
        transactionTemplate.executeWithoutResult(status -> userRepository.applyPointsIfNewer(userId, 42, NOON));

        Integer updated = transactionTemplate.execute(status ->
                userRepository.applyPointsIfNewer(userId, 42, NOON));

        assertThat(updated).as("the watermark is strictly newer, so a repeat changes nothing").isZero();
        assertThat(pointsOf(userId)).isEqualTo(42);
    }

    @Test
    void concurrentEventsCannotLoseTheFresherTotal() throws Exception {
        UUID userId = freshUser();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> stale = () -> transactionTemplate.execute(status ->
                    userRepository.applyPointsIfNewer(userId, 5, NOON));
            Callable<Integer> fresh = () -> transactionTemplate.execute(status ->
                    userRepository.applyPointsIfNewer(userId, 42, NOON.plusHours(1)));

            List<Future<Integer>> results = executor.invokeAll(List.of(stale, fresh, stale, fresh, stale));
            for (Future<Integer> result : results) {
                result.get();
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(pointsOf(userId))
                .as("whatever the interleaving, the newest total has to survive")
                .isEqualTo(42);
    }

    @Test
    void aProfileChangeDoesNotWriteBackPointsSettledMeanwhile() throws Exception {
        UUID userId = freshUser();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            transactionTemplate.executeWithoutResult(status -> {
                User loaded = userRepository.findById(userId).orElseThrow();
                try {
                    executor.submit(() -> transactionTemplate.execute(settled ->
                            userRepository.applyPointsIfNewer(userId, 42, NOON))).get();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
                loaded.changeLanguage(Language.PL);
            });
        } finally {
            executor.shutdownNow();
        }

        User stored = transactionTemplate.execute(status -> userRepository.findById(userId).orElseThrow());
        assertThat(stored.getLanguage()).isEqualTo(Language.PL);
        assertThat(stored.getPoints()).as("the profile write must not restore the points it read").isEqualTo(42);
        assertThat(stored.getPointsCalculatedAt()).isEqualTo(NOON);
    }

    private int pointsOf(UUID userId) {
        return transactionTemplate.execute(status -> userRepository.findById(userId).orElseThrow().getPoints());
    }
}
