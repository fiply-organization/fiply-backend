package com.fiply.users.internal;

import com.fiply.shared.StatsRange;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;

@Service
@RequiredArgsConstructor
public class AdminUserReturnsService {

    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    @Value("${app.display-zone:Europe/Warsaw}")
    private String displayZone;

    @Transactional(readOnly = true)
    public AdminUserReturns returns(LocalDate from, LocalDate to) {
        StatsRange range = StatsRange.of(from, to, LocalDate.now(clock.withZone(ZoneId.of(displayZone))));
        return new AdminUserReturns(range.from(), range.to(), jdbcTemplate.query("""
                        select n.days,
                               count(u.id) as accounts,
                               count(u.id) filter (
                                   where u.last_seen_at >= u.created_at + n.days * interval '24 hours') as returned
                        from (values (1), (7), (30)) as n(days)
                        left join users u on not u.demo
                              and u.created_at >= (?::date)::timestamp at time zone ?
                              and u.created_at < (?::date)::timestamp at time zone ?
                              and u.created_at <= ?::timestamptz - n.days * interval '24 hours'
                        group by n.days
                        order by n.days
                        """,
                (row, rowNum) -> new AdminUserReturns.After(row.getInt("days"), row.getLong("accounts"),
                        row.getLong("returned")),
                range.from(), displayZone, range.endExclusive(), displayZone, OffsetDateTime.now(clock)));
    }
}
