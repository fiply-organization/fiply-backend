package com.fiply.groups.internal;

import com.fiply.groups.GroupActivation;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class GroupActivationQuery {

    private final JdbcTemplate jdbcTemplate;

    GroupActivation among(Collection<UUID> players) {
        String[] ids = players.stream().map(UUID::toString).toArray(String[]::new);
        return new GroupActivation(
                found("select distinct user_id from group_members where user_id = any (?::uuid[])", ids),
                found("select user_id from group_inviters where user_id = any (?::uuid[])", ids),
                jdbcTemplate.queryForObject("select min(first_invited_at) from group_inviters", OffsetDateTime.class));
    }

    private Set<UUID> found(String sql, String[] ids) {
        return Set.copyOf(jdbcTemplate.queryForList(sql, UUID.class, (Object) ids));
    }
}
