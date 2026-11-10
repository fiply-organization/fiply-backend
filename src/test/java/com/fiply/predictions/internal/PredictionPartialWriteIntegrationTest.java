package com.fiply.predictions.internal;

import com.fiply.IntegrationTest;
import com.fiply.predictions.internal.domain.UserPrediction;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class PredictionPartialWriteIntegrationTest {

    private static final UUID PLAYER = UUID.fromString("c0000000-0000-0000-0000-0000000005b1");
    private static final long FIXTURE = 981301L;

    @Autowired
    UserPredictionRepository repository;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from user_predictions where user_id = ?", PLAYER);
    }

    @Test
    void changingAPickKeepsAKickoffMovedWhileItWasBeingSaved() {
        OffsetDateTime planned = OffsetDateTime.of(2026, 12, 1, 18, 0, 0, 0, ZoneOffset.UTC);
        OffsetDateTime moved = planned.plusDays(2);
        UUID betId = repository.save(UserPrediction.exactScore(PLAYER, FIXTURE, 1, 0)
                .inCompetition(990001L, 2026).kickingOffAt(planned)).getId();

        transactionTemplate.executeWithoutResult(status -> {
            UserPrediction bet = repository.findById(betId).orElseThrow();
            jdbcTemplate.update("update user_predictions set kickoff_at = ? where id = ?", moved, betId);
            bet.updateScore(2, 2);
        });

        OffsetDateTime kickoff = jdbcTemplate.queryForObject(
                "select kickoff_at from user_predictions where id = ?", OffsetDateTime.class, betId);
        assertThat(kickoff.toInstant()).isEqualTo(moved.toInstant());
        assertThat(jdbcTemplate.queryForObject(
                "select predicted_home_goals from user_predictions where id = ?", Integer.class, betId)).isEqualTo(2);
    }
}
