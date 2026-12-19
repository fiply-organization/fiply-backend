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
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class AdminGroupSeriesService {

    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    @Value("${app.display-zone:Europe/Warsaw}")
    private String displayZone;

    @Transactional(readOnly = true)
    public AdminGroupSeries series(LocalDate from, LocalDate to, StatsGrain grain) {
        ZoneId zone = ZoneId.of(displayZone);
        StatsRange range = StatsRange.of(from, to, LocalDate.now(clock.withZone(zone)));
        StatsGrain used = grain.within(range);
        Map<LocalDateTime, Long> created = perSlot("""
                select date_trunc(?, created_at at time zone ?) as slot, count(*) as n
                from groups
                where created_at >= (?::date)::timestamp at time zone ?
                  and created_at < (?::date)::timestamp at time zone ?
                group by 1
                """, range, used);
        Map<LocalDateTime, Long> joins = perSlot("""
                select date_trunc(?, joined_at at time zone ?) as slot, count(*) as n
                from group_members
                where role <> 'OWNER'
                  and joined_at >= (?::date)::timestamp at time zone ?
                  and joined_at < (?::date)::timestamp at time zone ?
                group by 1
                """, range, used);
        long before = Objects.requireNonNull(jdbcTemplate.queryForObject(
                "select count(*) from groups where created_at < (?::date)::timestamp at time zone ?",
                Long.class, range.from(), displayZone));
        return new AdminGroupSeries(range.from(), range.to(), used, before,
                used.slots(range, zone, clock.instant()).stream()
                        .map(slot -> new AdminGroupSeries.Day(slot.toLocalDate(), slot, created.getOrDefault(slot, 0L),
                                joins.getOrDefault(slot, 0L)))
                        .toList(),
                jdbcTemplate.query("""
                                select case when n = 1 then '1' when n <= 3 then '2-3' when n <= 5 then '4-5'
                                            when n <= 10 then '6-10' else '11+' end as members,
                                       min(n) as smallest, count(*) as groups
                                from (select g.id, count(m.id) as n
                                      from groups g left join group_members m on m.group_id = g.id
                                      group by g.id) sized
                                group by 1 order by smallest
                                """,
                        (row, rowNum) -> new AdminGroupSeries.Size(row.getString("members"), row.getLong("groups"))));
    }

    private Map<LocalDateTime, Long> perSlot(String sql, StatsRange range, StatsGrain grain) {
        Map<LocalDateTime, Long> counts = new HashMap<>();
        jdbcTemplate.query(sql, row -> {
            counts.put(row.getObject("slot", LocalDateTime.class), row.getLong("n"));
        }, grain.unit(), displayZone, range.from(), displayZone, range.endExclusive(), displayZone);
        return counts;
    }
}
