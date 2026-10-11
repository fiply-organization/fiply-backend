package com.fiply.football.internal.client.config;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;

@Component
public class ApiFootballQuota {

    private volatile Snapshot latest;

    public record Snapshot(Integer dayRemaining, Integer dayLimit,
                           Integer minuteRemaining, Integer minuteLimit,
                           Instant observedAt) {
    }

    void observe(String dayRemaining, String dayLimit, String minuteRemaining, String minuteLimit) {
        Snapshot snapshot = new Snapshot(number(dayRemaining), number(dayLimit),
                number(minuteRemaining), number(minuteLimit), Instant.now());
        if (snapshot.dayRemaining() == null && snapshot.minuteRemaining() == null) {
            return;
        }
        latest = snapshot;
    }

    public Optional<Snapshot> latest() {
        return Optional.ofNullable(latest);
    }

    private static Integer number(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Integer.valueOf(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
