package com.fiply.groups.internal;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class GroupInviters {

    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    @Transactional
    public void remember(UUID userId) {
        jdbcTemplate.update("""
                insert into group_inviters (user_id, first_invited_at) values (?, ?)
                on conflict (user_id) do nothing
                """, userId, OffsetDateTime.now(clock));
    }

    @Transactional(readOnly = true)
    public Optional<OffsetDateTime> firstInvitedAt(UUID userId) {
        return jdbcTemplate.queryForList("select first_invited_at from group_inviters where user_id = ?",
                OffsetDateTime.class, userId).stream().findFirst();
    }

    @Transactional
    public void forget(UUID userId) {
        jdbcTemplate.update("delete from group_inviters where user_id = ?", userId);
    }
}
