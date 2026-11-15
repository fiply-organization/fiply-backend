package com.fiply.scoring.internal;

import com.fiply.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@Sql("/db/scoring-e2e-seed.sql")
class ScoringIntegrationTest {

    @Autowired
    ScoringService scoringService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    TransactionTemplate transactionTemplate;

    @AfterEach
    void restoreTheSeededResult() {
        setResult(2, 1);
    }

    @Test
    void rescore_scoresPredictionsOfFinishedFixture() {
        scoringService.rescore(980001L);

        Integer total = jdbcTemplate.queryForObject(
                "select coalesce(sum(global_points), 0) from user_predictions where fixture_api_id = 980001",
                Integer.class);
        assertThat(total).as("exact score 4 plus scorer 2 from the default ruleset").isEqualTo(6);
        assertThat(betColumn("EXACT_SCORE", "result")).isEqualTo("WON");
        assertThat(betColumn("EXACT_SCORE", "outcome")).isEqualTo("EXACT_HIT");
        assertThat(betColumn("SCORER", "result")).isEqualTo("WON");
        assertThat(betColumn("SCORER", "outcome")).isEqualTo("HIT");
    }

    @Test
    void rescore_waitingForAnotherSettlementScoresTheResultAsItIsOnceItsTurnComes() throws Exception {
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CompletableFuture<Void> otherSettlement = CompletableFuture.runAsync(() ->
                transactionTemplate.executeWithoutResult(status -> {
                    jdbcTemplate.queryForObject(
                            "select 1 from pg_advisory_xact_lock(hashtext('points-settlement'))", Integer.class);
                    locked.countDown();
                    await(release);
                }));
        assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();

        CompletableFuture<Void> rescore = CompletableFuture.runAsync(() -> scoringService.rescore(980001L));
        awaitAWaiterOnTheSettlementLock();
        setResult(1, 3);
        release.countDown();
        otherSettlement.get(10, TimeUnit.SECONDS);
        rescore.get(10, TimeUnit.SECONDS);

        assertThat(betColumn("EXACT_SCORE", "result"))
                .as("the result was corrected to 1-3 while this rescore queued, so a 2-1 pick must not win "
                        + "on a result read before the lock")
                .isEqualTo("LOST");
    }

    private void awaitAWaiterOnTheSettlementLock() throws InterruptedException {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(10));
        while (Instant.now().isBefore(deadline)) {
            Integer waiting = jdbcTemplate.queryForObject(
                    "select count(*) from pg_locks where locktype = 'advisory' and not granted", Integer.class);
            if (waiting != null && waiting > 0) {
                return;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("the rescore never queued on the settlement lock");
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError("the test never released the settlement lock");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private void setResult(int home, int away) {
        jdbcTemplate.update("update fixtures set goals_home = ?, goals_away = ?, fulltime_home = ?, fulltime_away = ? "
                + "where api_id = 980001", home, away, home, away);
    }

    private String betColumn(String type, String column) {
        return jdbcTemplate.queryForObject(
                "select " + column + " from user_predictions where fixture_api_id = 980001 and bet_type = ?",
                String.class, type);
    }
}
