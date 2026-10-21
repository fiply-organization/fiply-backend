package com.fiply.config;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
class EventPublicationMetrics implements MeterBinder {

    private static final String INCOMPLETE = "SELECT count(*) FROM event_publication WHERE completion_date IS NULL";
    private static final String FAILED = INCOMPLETE + " AND status = 'FAILED'";

    private final JdbcTemplate jdbc;

    EventPublicationMetrics(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        Gauge.builder("events.publications.incomplete", this, metrics -> metrics.count(INCOMPLETE))
                .description("Event publications whose listener has not completed yet")
                .register(registry);
        Gauge.builder("events.publications.failed", this, metrics -> metrics.count(FAILED))
                .description("Event publications whose listener failed and waits for a resubmission")
                .register(registry);
    }

    private double count(String sql) {
        try {
            Long count = jdbc.queryForObject(sql, Long.class);
            return count == null ? Double.NaN : count;
        } catch (DataAccessException e) {
            return Double.NaN;
        }
    }
}
