package com.fiply.groups.internal;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.OffsetDateTime;

@Component
@RequiredArgsConstructor
class GroupEntries {

    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    void record(Kind kind) {
        record(kind, 1);
    }

    void record(Kind kind, int times) {
        if (times > 0) {
            jdbcTemplate.update("""
                    insert into group_entry_events (kind, occurred_at)
                    select ?, ? from generate_series(1, ?)
                    """, kind.name(), OffsetDateTime.now(clock), times);
        }
    }

    enum Kind {
        INVITATION_SENT,
        INVITATION_ACCEPTED,
        INVITATION_DECLINED,
        INVITATION_WITHDRAWN,
        JOINED_BY_CODE
    }
}
