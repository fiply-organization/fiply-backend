package com.typer.scoring.internal;

import com.typer.TestcontainersConfiguration;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "football.sync.enabled=false")
@Import(TestcontainersConfiguration.class)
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
                    .isEqualTo(4);

            Double ranked = redis.opsForZSet().score("leaderboard:global", SCORER.toString());
            assertThat(ranked)
                    .as("leaderboard listens to the same event, so one publication feeds both")
                    .isNotNull();
            assertThat(ranked.intValue()).isEqualTo(4);
        });
    }

    @Test
    void rescoringTheSameMatchTwiceDoesNotDoubleAnybodyTotal() {
        scoringService.rescore(FIXTURE);
        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(jdbcTemplate.queryForObject("select points from users where id = ?", Integer.class, SCORER))
                        .isEqualTo(4));

        scoringService.rescore(FIXTURE);

        Awaitility.await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(jdbcTemplate.queryForObject("select points from users where id = ?", Integer.class, SCORER))
                    .as("the event carries a total, so a replay converges instead of accumulating")
                    .isEqualTo(4);
            assertThat(redis.opsForZSet().score("leaderboard:global", SCORER.toString()).intValue())
                    .isEqualTo(4);
        });
    }
}
