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
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class SettlementFanOutIntegrationTest {

    private static final int PLAYERS = 500;
    private static final long FIXTURE = 982001L;
    private static final String PLAYER_PREFIX = "fa000000-0000-0000-0000-";
    private static final String BET_PREFIX = "fb000000-0000-0000-0000-";

    @Autowired
    PredictionScoringApi scoringApi;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    StringRedisTemplate redis;

    @Autowired
    @Qualifier("applicationTaskExecutor")
    ThreadPoolTaskExecutor listenerExecutor;

    @BeforeEach
    void fiveHundredPlayersBetOnOneMatch() {
        cleanUp();
        jdbcTemplate.batchUpdate("""
                insert into users (id, login, email, role, status, points, created_at, updated_at)
                values (?::uuid, ?, ?, 'USER', 'ACTIVE', 0, now(), now())
                """, IntStream.range(0, PLAYERS)
                .mapToObj(i -> new Object[]{player(i), "fanout" + i, "fanout" + i + "@example.com"})
                .toList());
        jdbcTemplate.batchUpdate("""
                insert into user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, bet_type,
                                              predicted_home_goals, predicted_away_goals, result, global_points,
                                              created_at, updated_at, kickoff_at)
                values (?::uuid, ?::uuid, 'MATCH', ?, 990001, 'EXACT_SCORE', 2, 1, 'PENDING', 0, now(), now(), now())
                """, IntStream.range(0, PLAYERS)
                .mapToObj(i -> new Object[]{bet(i), player(i), FIXTURE})
                .toList());
    }

    @AfterEach
    void cleanUp() {
        String players = PLAYER_PREFIX + "%";
        jdbcTemplate.update("delete from user_predictions where user_id::text like ?", players);
        jdbcTemplate.update("delete from rank_changes where user_id::text like ?", players);
        jdbcTemplate.update("delete from rank_days where user_id::text like ?", players);
        jdbcTemplate.update("delete from player_rank_seasons where user_id::text like ?", players);
        jdbcTemplate.update("delete from user_achievements where user_id::text like ?", players);
        jdbcTemplate.update("delete from users where id::text like ?", players);
        List<String> ids = IntStream.range(0, PLAYERS).mapToObj(SettlementFanOutIntegrationTest::player).toList();
        redis.opsForZSet().remove("leaderboard:global", ids.toArray());
        redis.opsForHash().delete("leaderboard:calculated-at", ids.toArray());
    }

    @Test
    void listenersRunOnABoundedPoolThatQueuesInsteadOfBlockingThePublisher() {
        assertThat(listenerExecutor.getCorePoolSize()).isEqualTo(8);
        assertThat(listenerExecutor.getQueueCapacity())
                .as("an unbounded queue: a settlement fanning out never waits for a free worker, "
                        + "which with a blocking limit would deadlock settlements holding every slot")
                .isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    void settlingFiveHundredBetsReachesEveryPlayerWithoutAFailedListener() {
        long completedBefore = listenerExecutor.getThreadPoolExecutor().getCompletedTaskCount();

        scoringApi.applyOutcomes(FIXTURE, IntStream.range(0, PLAYERS)
                .mapToObj(i -> new BetOutcome(UUID.fromString(bet(i)), PredictionOutcome.EXACT_HIT, 3, 4))
                .toList());

        Awaitility.await().atMost(Duration.ofSeconds(120)).untilAsserted(() -> {
            assertThat(jdbcTemplate.queryForObject(
                    "select count(*) from users where id::text like ? and points = 3",
                    Integer.class, PLAYER_PREFIX + "%"))
                    .isEqualTo(PLAYERS);
            assertThat(redis.opsForZSet().score("leaderboard:global", player(PLAYERS - 1))).isEqualTo(3.0);
            assertThat(jdbcTemplate.queryForObject(
                    "select count(*) from event_publication where serialized_event like ?",
                    Integer.class, "%" + PLAYER_PREFIX + "%"))
                    .as("every one of the ~2000 listener runs completed, none is left failed or pending")
                    .isZero();
            assertThat(listenerExecutor.getThreadPoolExecutor().getCompletedTaskCount() - completedBefore)
                    .as("the listeners ran on this pool, not on an unbounded fallback executor")
                    .isGreaterThanOrEqualTo(PLAYERS);
        });
    }

    private static String player(int i) {
        return PLAYER_PREFIX + "%012d".formatted(i);
    }

    private static String bet(int i) {
        return BET_PREFIX + "%012d".formatted(i);
    }
}
