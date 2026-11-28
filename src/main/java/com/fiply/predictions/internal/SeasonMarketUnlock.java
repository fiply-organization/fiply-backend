package com.fiply.predictions.internal;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;

@Component
@RequiredArgsConstructor
public class SeasonMarketUnlock {

    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    public record State(boolean unlocked, OffsetDateTime changedAt) {
    }

    public boolean isOn() {
        return state().unlocked();
    }

    @Transactional(readOnly = true)
    public State state() {
        return jdbcTemplate.queryForObject(
                "select unlocked, changed_at from season_market_unlock where id = 1",
                (row, index) -> new State(row.getBoolean("unlocked"),
                        row.getObject("changed_at", OffsetDateTime.class)));
    }

    @Transactional
    public State set(boolean unlocked) {
        jdbcTemplate.update("update season_market_unlock set unlocked = ?, changed_at = ? where id = 1",
                unlocked, OffsetDateTime.now(clock));
        return state();
    }
}
