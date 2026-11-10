package com.fiply.predictions.internal;

import com.fiply.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class AdminPredictionStatsIntegrationTest {

    private static final UUID SETTLED_ONLY = UUID.fromString("c0000000-0000-0000-0000-0000000005a1");
    private static final UUID STILL_EDITING = UUID.fromString("c0000000-0000-0000-0000-0000000005a2");

    @Autowired
    AdminPredictionStatsService statsService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from user_predictions where user_id in (?, ?)", SETTLED_ONLY, STILL_EDITING);
    }

    @Test
    void aBetSettledTodayDoesNotMakeItsLongIdlePlayerActive() {
        long before = statsService.stats().activePlayers7Days();
        OffsetDateTime longAgo = OffsetDateTime.now().minusDays(40);

        insertBet(SETTLED_ONLY, 981201L, "WON", longAgo, OffsetDateTime.now());
        insertBet(STILL_EDITING, 981202L, "PENDING", longAgo, OffsetDateTime.now());

        assertThat(statsService.stats().activePlayers7Days())
                .as("only the player who changed a pending bet counts, not the one whose bet was settled")
                .isEqualTo(before + 1);
    }

    private void insertBet(UUID userId, long fixtureApiId, String result, OffsetDateTime createdAt,
                           OffsetDateTime updatedAt) {
        jdbcTemplate.update("""
                insert into user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, bet_type,
                                              predicted_home_goals, predicted_away_goals, result, global_points,
                                              created_at, updated_at, kickoff_at)
                values (?, ?, 'MATCH', ?, 990001, 'EXACT_SCORE', 2, 1, ?, 0, ?, ?, now())
                """, UUID.randomUUID(), userId, fixtureApiId, result, createdAt, updatedAt);
    }
}
