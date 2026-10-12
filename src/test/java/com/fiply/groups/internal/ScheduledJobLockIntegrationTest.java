package com.fiply.groups.internal;

import com.fiply.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class ScheduledJobLockIntegrationTest {

    private static final String LOCK = "groups.season-freeze";

    @Autowired
    GroupSeasonFreezeJob job;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void releaseLock() {
        jdbcTemplate.update("delete from shedlock where name = ?", LOCK);
    }

    @Test
    void aRunTakesTheLockAndHandsItBackWhenDone() {
        job.freezeFinishedSeasons();

        Boolean released = jdbcTemplate.queryForObject(
                "select lock_until <= now() at time zone 'utc' from shedlock where name = ?", Boolean.class, LOCK);
        assertThat(released).as("the next run, on this copy or another one, may go ahead").isTrue();
    }

    @Test
    void aRunIsSkippedWhileAnotherCopyHoldsTheLock() {
        jdbcTemplate.update("""
                insert into shedlock (name, lock_until, locked_at, locked_by)
                values (?, now() at time zone 'utc' + interval '1 hour', now() at time zone 'utc', 'old-copy')
                """, LOCK);

        job.freezeFinishedSeasons();

        String holder = jdbcTemplate.queryForObject("select locked_by from shedlock where name = ?", String.class,
                LOCK);
        assertThat(holder).as("during a deploy the old copy keeps the job, the new one stays out").isEqualTo("old-copy");
    }
}
