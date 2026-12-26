package com.fiply.config;

import com.fiply.shared.JobRuns;
import com.fiply.shared.LogMasking;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;

@Component
@RequiredArgsConstructor
@Slf4j
class JobRunRecorder implements JobRuns {

    private static final int MAX_ERROR = 500;

    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    @Override
    public void record(String jobName, Runnable run) {
        long startedAt = System.nanoTime();
        try {
            run.run();
        } catch (Throwable e) {
            save(jobName, startedAt, e);
            throw e;
        }
        save(jobName, startedAt, null);
    }

    private void save(String jobName, long startedAt, Throwable failure) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        try {
            jdbcTemplate.update("""
                            insert into job_runs (name, finished_at, duration_ms, succeeded, last_failed_at, last_error)
                            values (?, ?, ?, ?, ?, ?)
                            on conflict (name) do update
                            set finished_at = excluded.finished_at,
                                duration_ms = excluded.duration_ms,
                                succeeded = excluded.succeeded,
                                last_failed_at = coalesce(excluded.last_failed_at, job_runs.last_failed_at),
                                last_error = coalesce(excluded.last_error, job_runs.last_error)
                            """,
                    jobName, now, Duration.ofNanos(System.nanoTime() - startedAt).toMillis(), failure == null,
                    failure == null ? null : now, failure == null ? null : summary(failure));
        } catch (DataAccessException e) {
            log.warn("Could not record the run of job {}: {}", jobName, e.getClass().getSimpleName());
        }
    }

    private static String summary(Throwable failure) {
        String text = LogMasking.apply(failure.getClass().getSimpleName()
                + (failure.getMessage() == null ? "" : ": " + failure.getMessage()));
        return text.length() <= MAX_ERROR ? text : text.substring(0, MAX_ERROR);
    }
}
