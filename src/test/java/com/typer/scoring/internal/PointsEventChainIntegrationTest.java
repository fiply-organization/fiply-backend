package com.typer.scoring.internal;

import com.typer.IntegrationTest;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@Sql("/db/scoring-e2e-seed.sql")
class PointsEventChainIntegrationTest {

    private static final long FIXTURE = 980001L;
    private static final UUID SCORER = UUID.fromString("e2e00000-0000-0000-0000-000000000001");

    @Autowired
    ScoringService scoringService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    StringRedisTemplate redis;

    @BeforeEach
    void startFromAnUnsettledMatch() {
        jdbcTemplate.update("""
                update user_predictions set result = 'PENDING', outcome = null, global_points = 0, settled_at = null
                where user_id = ?
                """, SCORER);
    }

    @Test
    void settlingAMatchReachesBothThePlayerTotalAndTheLeaderboard() {
        redis.delete(java.util.List.of("leaderboard:global", "leaderboard:calculated-at"));
        jdbcTemplate.update("update users set points = 0, points_calculated_at = null where id = ?", SCORER);

        scoringService.rescore(FIXTURE);

        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            Integer stored = jdbcTemplate.queryForObject(
                    "select points from users where id = ?", Integer.class, SCORER);
            assertThat(stored)
                    .as("users listens to the points event and stores the absolute total")
                    .isEqualTo(6);

            Double ranked = redis.opsForZSet().score("leaderboard:global", SCORER.toString());
            assertThat(ranked)
                    .as("leaderboard listens to the same event, so one publication feeds both")
                    .isNotNull();
            assertThat(ranked.intValue()).isEqualTo(6);
        });
    }

    @Test
    void settlingAMatchLeavesNoEventPublicationBehind() {
        scoringService.rescore(FIXTURE);

        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from event_publication where serialized_event like ?",
                        Integer.class, "%" + SCORER + "%"))
                        .as("completed publications are deleted, so the table does not grow with every match")
                        .isZero());
    }

    @Test
    void rescoringTheSameMatchTwiceDoesNotDoubleAnybodyTotal() {
        scoringService.rescore(FIXTURE);
        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(jdbcTemplate.queryForObject("select points from users where id = ?", Integer.class, SCORER))
                        .isEqualTo(6));

        scoringService.rescore(FIXTURE);

        Awaitility.await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(jdbcTemplate.queryForObject("select points from users where id = ?", Integer.class, SCORER))
                    .as("the event carries a total, so a replay converges instead of accumulating")
                    .isEqualTo(6);
            assertThat(redis.opsForZSet().score("leaderboard:global", SCORER.toString()).intValue())
                    .isEqualTo(6);
        });
    }
}
