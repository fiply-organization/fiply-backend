package com.fiply.groups.internal;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class NoGroupPushes {

    private static final String WAITING = """
            from unnest(?::uuid[]) as player (id)
            where not exists (select 1 from group_members member where member.user_id = player.id)
              and not exists (select 1 from no_group_pushes sent where sent.user_id = player.id)
            """;

    private final JdbcTemplate jdbcTemplate;

    @Transactional(readOnly = true)
    public List<UUID> waitingAmong(Collection<UUID> players) {
        return jdbcTemplate.queryForList("select player.id " + WAITING, UUID.class, (Object) textArray(players));
    }

    @Transactional
    public List<UUID> claim(Collection<UUID> players, OffsetDateTime now) {
        return jdbcTemplate.queryForList("insert into no_group_pushes (user_id, sent_at) select player.id, ? "
                        + WAITING + " on conflict (user_id) do nothing returning user_id",
                UUID.class, now, textArray(players));
    }

    @Transactional(readOnly = true)
    public Optional<OffsetDateTime> sentAt(UUID userId) {
        return jdbcTemplate.queryForList("select sent_at from no_group_pushes where user_id = ?",
                OffsetDateTime.class, userId).stream().findFirst();
    }

    @Transactional
    public void forget(UUID userId) {
        jdbcTemplate.update("delete from no_group_pushes where user_id = ?", userId);
    }

    private static String[] textArray(Collection<UUID> players) {
        return players.stream().map(UUID::toString).toArray(String[]::new);
    }
}
