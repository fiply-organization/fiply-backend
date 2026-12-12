package com.fiply.predictions.internal;

import com.fiply.predictions.internal.port.CurrentUserPort;
import com.fiply.shared.events.AdminActionEvent;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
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
    private final ApplicationEventPublisher eventPublisher;
    private final CurrentUserPort currentUserPort;

    public record State(boolean unlocked, @Nullable OffsetDateTime closesAt, OffsetDateTime changedAt) {
    }

    public record Window(@Nullable OffsetDateTime closesAt) {
    }

    public boolean isOn() {
        return window() != null;
    }

    public @Nullable Window window() {
        State state = state();
        if (!state.unlocked()
                || state.closesAt() != null && !OffsetDateTime.now(clock).isBefore(state.closesAt())) {
            return null;
        }
        return new Window(state.closesAt());
    }

    @Transactional(readOnly = true)
    public State state() {
        return jdbcTemplate.queryForObject(
                "select unlocked, closes_at, changed_at from season_market_unlock where id = 1",
                (row, index) -> new State(row.getBoolean("unlocked"),
                        row.getObject("closes_at", OffsetDateTime.class),
                        row.getObject("changed_at", OffsetDateTime.class)));
    }

    @Transactional
    public State set(boolean unlocked, @Nullable OffsetDateTime closesAt) {
        jdbcTemplate.update(
                "update season_market_unlock set unlocked = ?, closes_at = ?, changed_at = ? where id = 1",
                unlocked, closesAt, OffsetDateTime.now(clock));
        currentUserPort.signedInUserId().ifPresent(adminId -> eventPublisher.publishEvent(AdminActionEvent.of(adminId,
                unlocked ? "UNLOCK_SEASON_PICKS" : "LOCK_SEASON_PICKS", "SETTING", "season-market-unlock",
                closesAt == null ? null : "until " + closesAt, OffsetDateTime.now(clock))));
        return state();
    }
}
