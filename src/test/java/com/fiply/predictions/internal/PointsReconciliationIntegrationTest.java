package com.fiply.predictions.internal;

import com.fiply.IntegrationTest;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class PointsReconciliationIntegrationTest {

    private static final UUID PLAYER = UUID.fromString("ec000000-0000-0000-0000-000000000001");

    @Autowired
    PointsReconciliation reconciliation;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void aPlayerWhoseTotalDriftedAndWhoseRankingWasLost() {
        cleanUp();
        jdbcTemplate.update("""
                insert into users (id, login, email, role, status, points, points_calculated_at, created_at, updated_at)
                values (?, 'drifted', 'drifted@example.com', 'USER', 'ACTIVE', 1, now() - interval '1 day', now(), now())
                """, PLAYER);
        settledBet(UUID.fromString("ec000000-0000-0000-0000-0000000000b1"), 983001L, 3);
        settledBet(UUID.fromString("ec000000-0000-0000-0000-0000000000b2"), 983002L, 1);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from user_predictions where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from rank_changes where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from rank_days where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from player_rank_seasons where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from player_achievement_levels where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from users where id = ?", PLAYER);
    }

    @Test
    void theNightlyPassPutsTheTrueTotalBackEverywhere() {
        reconciliation.republishEveryTotal();

        Awaitility.await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            assertThat(jdbcTemplate.queryForObject("select points from users where id = ?", Integer.class, PLAYER))
                    .as("the stored total had drifted to 1, the bets say 4")
                    .isEqualTo(4);
            assertThat(jdbcTemplate.queryForObject("select count(*) from event_publication", Integer.class))
                    .isZero();
        });
    }

    private void settledBet(UUID betId, long fixtureApiId, int points) {
        jdbcTemplate.update("""
                insert into user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, bet_type,
                                              predicted_home_goals, predicted_away_goals, result, outcome,
                                              global_points, settled_at, created_at, updated_at, kickoff_at)
                values (?, ?, 'MATCH', ?, 990001, 'EXACT_SCORE', 2, 1, 'WON', 'EXACT_HIT', ?, now(), now(), now(), now())
                """, betId, PLAYER, fixtureApiId, points);
    }
}
