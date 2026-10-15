package com.fiply.football.internal.sync;

import com.fiply.IntegrationTest;
import net.javacrumbs.shedlock.core.DefaultLockingTaskExecutor;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

@IntegrationTest
@Import(SyncJobRunnerIntegrationTest.ProbeConfiguration.class)
class SyncJobRunnerIntegrationTest {

    @Autowired
    SyncJobRunner runner;

    @Autowired
    SyncJobLocks locks;

    @Autowired
    LockProvider lockProvider;

    @Autowired
    LockedProbe probe;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from shedlock where name in ('football.kit-backfill', 'football.standings', "
                + "'football.test-probe')");
    }

    @Test
    void aBackfillStartsUnderItsLockWithTheLimitsGivenForThisRunOnly() {
        BackfillLimits limits = runner.start(SyncJob.KIT_BACKFILL, 50, 0);

        assertThat(limits).isEqualTo(new BackfillLimits(50, 0));
        assertThat(runner.defaultLimits(SyncJob.KIT_BACKFILL)).contains(new BackfillLimits(2000, 5000));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            SyncJobLocks.LockState state = locks.byLockName().get("football.kit-backfill");
            assertThat(state).isNotNull();
            assertThat(state.lastStartedAt()).isNotNull();
            assertThat(state.running()).as("the lock is released once the run is over").isFalse();
        });
    }

    @Test
    void aJobWhoseLockIsHeldElsewhereIsRefused() {
        Optional<SimpleLock> held = lockProvider.lock(new LockConfiguration(Instant.now(), "football.standings",
                Duration.ofMinutes(1), Duration.ZERO));
        assertThat(held).isPresent();
        try {
            assertThat(locks.byLockName().get("football.standings").running()).isTrue();
            assertThatThrownBy(() -> runner.start(SyncJob.STANDINGS, null, null))
                    .isInstanceOf(SyncJobBusyException.class);
        } finally {
            held.get().unlock();
        }
    }

    @Test
    void aScheduledMethodCalledUnderItsOwnLockRunsInsteadOfSkippingItself() throws Throwable {
        Optional<SimpleLock> heldElsewhere = lockProvider.lock(new LockConfiguration(Instant.now(),
                "football.test-probe", Duration.ofMinutes(1), Duration.ZERO));
        assertThat(heldElsewhere).isPresent();
        probe.scheduledRun();
        heldElsewhere.get().unlock();
        assertThat(probe.runs()).as("the scheduled method is guarded by its lock in the first place").isZero();

        new DefaultLockingTaskExecutor(lockProvider).executeWithLock((Runnable) probe::scheduledRun,
                new LockConfiguration(Instant.now(), "football.test-probe", Duration.ofMinutes(1), Duration.ZERO));

        assertThat(probe.runs()).as("the runner holds the schedule's lock and then calls the scheduled method")
                .isEqualTo(1);
    }

    @TestConfiguration
    static class ProbeConfiguration {

        @Bean
        LockedProbe lockedProbe() {
            return new LockedProbe();
        }
    }

    static class LockedProbe {

        private final AtomicInteger runs = new AtomicInteger();

        @SchedulerLock(name = "football.test-probe")
        public void scheduledRun() {
            runs.incrementAndGet();
        }

        int runs() {
            return runs.get();
        }
    }
}
