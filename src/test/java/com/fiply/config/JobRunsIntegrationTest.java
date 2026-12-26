package com.fiply.config;

import com.fiply.IntegrationTest;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
@Import(JobRunsIntegrationTest.ProbeConfiguration.class)
class JobRunsIntegrationTest {

    private static final String JOB = "config.test-run-probe";

    @Autowired
    Probe probe;

    @Autowired
    AdminJobsController controller;

    @Autowired
    JobSchedule schedule;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from shedlock where name = ?", JOB);
        jdbcTemplate.update("delete from job_runs where name = ?", JOB);
    }

    @Test
    void aFailedRunLeavesItsErrorEvenInATransactionAndAGoodOneAfterItKeepsThatError() {
        IllegalStateException failure = new IllegalStateException("mail to someone@example.com refused");
        probe.failWith(failure);
        assertThatThrownBy(probe::run).isSameAs(failure);

        AdminJobsController.JobView failed = job();
        assertThat(probe.ranInTransaction()).isTrue();
        assertThat(failed.lastSucceeded()).isFalse();
        assertThat(failed.lastError()).isEqualTo("IllegalStateException: mail to <email>@example.com refused");
        assertThat(failed.lastDurationMs()).isNotNegative();

        probe.failWith(null);
        probe.run();

        AdminJobsController.JobView good = job();
        assertThat(good.lastSucceeded()).isTrue();
        assertThat(good.lastFailedAt()).isEqualTo(failed.lastFailedAt());
        assertThat(good.lastError()).isEqualTo(failed.lastError());
    }

    @Test
    void aRunSkippedBecauseAnotherCopyHoldsTheLockIsNotRecorded() {
        jdbcTemplate.update("""
                insert into shedlock (name, lock_until, locked_at, locked_by)
                values (?, now() at time zone 'utc' + interval '1 hour', now() at time zone 'utc', 'old-copy')
                """, JOB);

        probe.run();

        assertThat(job().lastFinishedAt()).isNull();
    }

    @Test
    void theNextStartIsKnownForCronAndIntervalJobs() {
        assertThat(schedule.nextStarts()).containsKeys("groups.season-freeze", "football.reference",
                "events.resubmit-failed", "football.kit-backfill", "ranks.elite-cut");
    }

    private AdminJobsController.JobView job() {
        return controller.jobs().stream().filter(job -> job.name().equals(JOB)).findFirst().orElseThrow();
    }

    @TestConfiguration
    static class ProbeConfiguration {

        @Bean
        Probe jobRunProbe() {
            return new Probe();
        }
    }

    static class Probe {

        private RuntimeException failure;
        private boolean ranInTransaction;

        public void failWith(RuntimeException failure) {
            this.failure = failure;
        }

        public boolean ranInTransaction() {
            return ranInTransaction;
        }

        @Transactional
        @SchedulerLock(name = JOB)
        public void run() {
            ranInTransaction = TransactionSynchronizationManager.isActualTransactionActive();
            if (failure != null) {
                throw failure;
            }
        }
    }
}
