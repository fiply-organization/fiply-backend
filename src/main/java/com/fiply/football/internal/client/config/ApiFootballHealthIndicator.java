package com.fiply.football.internal.client.config;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

@Component("apiFootball")
@RequiredArgsConstructor
class ApiFootballHealthIndicator implements HealthIndicator {

    private final ApiFootballQuota quota;

    @Override
    public Health health() {
        return quota.latest()
                .map(snapshot -> Health.up()
                        .withDetail("dayRemaining", snapshot.dayRemaining())
                        .withDetail("dayLimit", snapshot.dayLimit())
                        .withDetail("minuteRemaining", snapshot.minuteRemaining())
                        .withDetail("minuteLimit", snapshot.minuteLimit())
                        .withDetail("observedAt", snapshot.observedAt().toString())
                        .build())
                .orElseGet(() -> Health.up().withDetail("quota", "not observed yet").build());
    }
}
