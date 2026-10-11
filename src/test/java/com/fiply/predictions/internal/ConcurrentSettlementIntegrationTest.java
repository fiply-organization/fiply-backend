package com.fiply.predictions.internal;

import com.fiply.IntegrationTest;
import com.fiply.predictions.BetOutcome;
import com.fiply.predictions.PredictionScoringApi;
import com.fiply.shared.game.PredictionOutcome;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class ConcurrentSettlementIntegrationTest {

    private static final UUID PLAYER = UUID.fromString("c0000000-0000-0000-0000-000000000001");
    private static final long FIRST_FIXTURE = 981001L;
    private static final long SECOND_FIXTURE = 981002L;
    private static final UUID FIRST_BET = UUID.fromString("c0000000-0000-0000-0000-0000000000b1");
    private static final UUID SECOND_BET = UUID.fromString("c0000000-0000-0000-0000-0000000000b2");

    @Autowired
    PredictionScoringApi scoringApi;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    StringRedisTemplate redis;

    @BeforeEach
    void seed() {
        cleanUp();
        jdbcTemplate.update("""
                insert into users (id, login, email, role, status, points, created_at, updated_at)
                values (?, 'concurrent', 'concurrent@example.com', 'USER', 'ACTIVE', 0, now(), now())
                """, PLAYER);
        insertExactScoreBet(FIRST_BET, FIRST_FIXTURE);
        insertExactScoreBet(SECOND_BET, SECOND_FIXTURE);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from user_predictions where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from rank_changes where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from rank_days where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from player_rank_seasons where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from user_achievements where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from users where id = ?", PLAYER);
        redis.opsForZSet().remove("leaderboard:global", PLAYER.toString());
        redis.opsForHash().delete("leaderboard:calculated-at", PLAYER.toString());
    }

    @Test
    void twoMatchesSettledAtOnceBothReachThePlayerTotal() {
        CountDownLatch bothSummed = new CountDownLatch(2);

        CompletableFuture<Void> first = CompletableFuture.runAsync(() -> settle(FIRST_FIXTURE, FIRST_BET, bothSummed));
        CompletableFuture<Void> second = CompletableFuture.runAsync(() -> settle(SECOND_FIXTURE, SECOND_BET, bothSummed));
        CompletableFuture.allOf(first, second).join();

        Awaitility.await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            assertThat(jdbcTemplate.queryForObject("select points from users where id = ?", Integer.class, PLAYER))
                    .as("the second settlement sums after the first one committed, so neither match drops out")
                    .isEqualTo(6);
            Double ranked = redis.opsForZSet().score("leaderboard:global", PLAYER.toString());
            assertThat(ranked).isNotNull();
            assertThat(ranked.intValue()).isEqualTo(6);
            assertThat(jdbcTemplate.queryForObject("""
                    select count(*) from event_publication
                    where listener_id like '%RankListener%' and serialized_event like ?
                    """, Integer.class, "%" + PLAYER + "%"))
                    .as("both rank recalculations went through instead of colliding on the first insert")
                    .isZero();
        });
    }

    private void settle(long fixtureApiId, UUID betId, CountDownLatch bothSummed) {
        transactionTemplate.executeWithoutResult(status -> {
            scoringApi.applyOutcomes(fixtureApiId, List.of(new BetOutcome(betId, PredictionOutcome.EXACT_HIT, 3, 4)));
            bothSummed.countDown();
            try {
                bothSummed.await(3, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }

    private void insertExactScoreBet(UUID betId, long fixtureApiId) {
        jdbcTemplate.update("""
                insert into user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, bet_type,
                                              predicted_home_goals, predicted_away_goals, result, global_points,
                                              created_at, updated_at, kickoff_at)
                values (?, ?, 'MATCH', ?, 990001, 'EXACT_SCORE', 2, 1, 'PENDING', 0, now(), now(), now())
                """, betId, PLAYER, fixtureApiId);
    }
}
