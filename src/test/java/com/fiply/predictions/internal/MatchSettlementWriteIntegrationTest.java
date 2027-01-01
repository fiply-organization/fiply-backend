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
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class MatchSettlementWriteIntegrationTest {

    private static final UUID PLAYER = UUID.fromString("c0000000-0000-0000-0000-000000000002");
    private static final long FIXTURE = 981101L;
    private static final UUID EXACT_BET = UUID.fromString("c0000000-0000-0000-0000-0000000000c1");
    private static final UUID OTHER_BET = UUID.fromString("c0000000-0000-0000-0000-0000000000c2");

    @Autowired
    PredictionScoringApi scoringApi;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void seed() {
        cleanUp();
        jdbcTemplate.update("""
                insert into users (id, login, email, role, status, points, created_at, updated_at)
                values (?, 'settlewrite', 'settlewrite@example.com', 'USER', 'ACTIVE', 0, now(), now())
                """, PLAYER);
        insertBet(EXACT_BET, "EXACT_SCORE");
        insertBet(OTHER_BET, "SCORER");
    }

    @AfterEach
    void cleanUp() {
        Awaitility.await().atMost(Duration.ofSeconds(15)).until(() -> jdbcTemplate.queryForObject(
                "select count(*) from event_publication where serialized_event like ?",
                Integer.class, "%" + PLAYER + "%") == 0);
        jdbcTemplate.update("delete from user_predictions where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from rank_changes where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from rank_days where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from player_rank_seasons where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from player_achievement_levels where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from users where id = ?", PLAYER);
    }

    @Test
    void settlementWritesEveryBetAndACorrectionKeepsTheFirstStamp() {
        scoringApi.applyOutcomes(FIXTURE, List.of(
                new BetOutcome(EXACT_BET, PredictionOutcome.EXACT_HIT, 3, 4),
                new BetOutcome(OTHER_BET, PredictionOutcome.MISS, 0, 4)));

        Map<String, Object> exact = row(EXACT_BET);
        assertThat(exact.get("outcome")).isEqualTo("EXACT_HIT");
        assertThat(exact.get("result")).isEqualTo("WON");
        assertThat(exact.get("global_points")).isEqualTo(3);
        assertThat(exact.get("max_points")).isEqualTo(4);
        assertThat(exact.get("settled_at")).isNotNull();
        assertThat(row(OTHER_BET).get("result")).isEqualTo("LOST");
        Object firstStamp = exact.get("settled_at");

        scoringApi.applyOutcomes(FIXTURE, List.of(
                new BetOutcome(EXACT_BET, PredictionOutcome.MISS, 0, 4),
                new BetOutcome(OTHER_BET, PredictionOutcome.MISS, 0, 4)));

        Map<String, Object> corrected = row(EXACT_BET);
        assertThat(corrected.get("result")).isEqualTo("LOST");
        assertThat(corrected.get("global_points")).isEqualTo(0);
        assertThat(corrected.get("settled_at"))
                .as("a correction must not drag an old bet back into the recent-settled window")
                .isEqualTo(firstStamp);
    }

    @Test
    void settlingTheSameOutcomesAgainTouchesNoRow() {
        List<BetOutcome> outcomes = List.of(new BetOutcome(EXACT_BET, PredictionOutcome.EXACT_HIT, 3, 4));
        scoringApi.applyOutcomes(FIXTURE, outcomes);
        Object updatedAt = row(EXACT_BET).get("updated_at");

        scoringApi.applyOutcomes(FIXTURE, outcomes);

        assertThat(row(EXACT_BET).get("updated_at")).isEqualTo(updatedAt);
    }

    private Map<String, Object> row(UUID betId) {
        return jdbcTemplate.queryForMap("""
                select outcome, result, global_points, max_points, settled_at, updated_at
                from user_predictions where id = ?
                """, betId);
    }

    private void insertBet(UUID betId, String betType) {
        boolean scorer = "SCORER".equals(betType);
        jdbcTemplate.update("""
                insert into user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, bet_type,
                                              predicted_home_goals, predicted_away_goals, predicted_player_api_id,
                                              result, global_points, created_at, updated_at, kickoff_at)
                values (?, ?, 'MATCH', ?, 990001, ?, ?, ?, ?, 'PENDING', 0, ?, ?, now())
                """, betId, PLAYER, FIXTURE, betType, scorer ? null : 2, scorer ? null : 1, scorer ? 4003L : null,
                OffsetDateTime.now().minusDays(1), OffsetDateTime.now().minusDays(1));
    }
}
