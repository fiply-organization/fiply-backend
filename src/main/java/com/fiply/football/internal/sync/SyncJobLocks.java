package com.fiply.football.internal.sync;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class SyncJobLocks {

    private final JdbcTemplate jdbcTemplate;

    public Map<String, LockState> byLockName() {
        Map<String, LockState> states = new HashMap<>();
        jdbcTemplate.query("""
                        select name,
                               locked_at at time zone 'UTC' as locked_at,
                               lock_until > timezone('UTC', now()) as running
                        from shedlock
                        where name like 'football.%'
                        """,
                row -> {
                    states.put(row.getString("name"),
                            new LockState(row.getBoolean("running"), row.getObject("locked_at", OffsetDateTime.class)));
                });
        return states;
    }

    public record LockState(boolean running, OffsetDateTime lastStartedAt) {
    }
}
