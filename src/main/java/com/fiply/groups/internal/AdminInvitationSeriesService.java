package com.fiply.groups.internal;

import com.fiply.shared.StatsGrain;
import com.fiply.shared.StatsRange;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class AdminInvitationSeriesService {

    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    @Value("${app.display-zone:Europe/Warsaw}")
    private String displayZone;

    @Transactional(readOnly = true)
    public AdminInvitationSeries series(LocalDate from, LocalDate to, StatsGrain grain) {
        ZoneId zone = ZoneId.of(displayZone);
        StatsRange range = StatsRange.of(from, to, LocalDate.now(clock.withZone(zone)));
        StatsGrain used = grain.within(range);
        Map<LocalDateTime, AdminInvitationSeries.Day> perSlot = new HashMap<>();
        jdbcTemplate.query("""
                        select date_trunc(?, occurred_at at time zone ?) as slot,
                               count(*) filter (where kind = 'INVITATION_SENT') as sent,
                               count(*) filter (where kind = 'INVITATION_ACCEPTED') as accepted,
                               count(*) filter (where kind = 'INVITATION_DECLINED') as declined,
                               count(*) filter (where kind = 'INVITATION_WITHDRAWN') as withdrawn,
                               count(*) filter (where kind = 'JOINED_BY_CODE') as joined_by_code
                        from group_entry_events
                        where occurred_at >= (?::date)::timestamp at time zone ?
                          and occurred_at < (?::date)::timestamp at time zone ?
                        group by 1
                        """,
                row -> {
                    LocalDateTime slot = row.getObject("slot", LocalDateTime.class);
                    perSlot.put(slot, new AdminInvitationSeries.Day(slot.toLocalDate(), slot, row.getLong("sent"),
                            row.getLong("accepted"), row.getLong("declined"), row.getLong("withdrawn"),
                            row.getLong("joined_by_code")));
                }, used.unit(), displayZone, range.from(), displayZone, range.endExclusive(), displayZone);
        OffsetDateTime countedFrom = jdbcTemplate.queryForObject("select min(occurred_at) from group_entry_events",
                OffsetDateTime.class);
        long waiting = Objects.requireNonNull(
                jdbcTemplate.queryForObject("select count(*) from group_invitations", Long.class));
        return new AdminInvitationSeries(range.from(), range.to(), used, countedFrom, waiting,
                used.slots(range, zone, clock.instant()).stream()
                        .map(slot -> perSlot.getOrDefault(slot,
                                new AdminInvitationSeries.Day(slot.toLocalDate(), slot, 0, 0, 0, 0, 0)))
                        .toList());
    }
}
