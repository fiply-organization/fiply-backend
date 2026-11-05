package com.fiply.notifications.internal;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.lang.management.ManagementFactory;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class AdminPushStatsService {

    private static final String DELIVERIES_METRIC = "push.deliveries";

    private final JdbcTemplate jdbcTemplate;
    private final MeterRegistry meters;

    @Transactional(readOnly = true)
    public AdminPushStats stats() {
        List<AdminPushStats.Devices> devices = jdbcTemplate.query("""
                        select lower(platform) as platform, count(*) as registered,
                               count(*) filter (where last_seen_at >= now() - interval '30 days') as seen
                        from device_tokens
                        group by platform
                        order by platform
                        """,
                (row, rowNum) -> new AdminPushStats.Devices(row.getString("platform"), row.getLong("registered"),
                        row.getLong("seen")));
        long players = Objects.requireNonNull(
                jdbcTemplate.queryForObject("select count(distinct user_id) from device_tokens", Long.class));
        List<AdminPushStats.Deliveries> deliveries = meters.find(DELIVERIES_METRIC).counters().stream()
                .map(counter -> new AdminPushStats.Deliveries(counter.getId().getTag("platform"),
                        counter.getId().getTag("outcome"), (long) counter.count()))
                .sorted(Comparator.comparing(AdminPushStats.Deliveries::platform)
                        .thenComparing(AdminPushStats.Deliveries::outcome))
                .toList();
        return new AdminPushStats(devices, players, deliveries,
                Instant.ofEpochMilli(ManagementFactory.getRuntimeMXBean().getStartTime()));
    }
}
