package com.fiply.football.internal.client.config;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.stereotype.Component;

import java.util.function.Function;

@Component
class ApiFootballQuotaMetrics implements MeterBinder {

    private final ApiFootballQuota quota;

    ApiFootballQuotaMetrics(ApiFootballQuota quota) {
        this.quota = quota;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        register(registry, "api.football.quota.remaining", "day", ApiFootballQuota.Snapshot::dayRemaining);
        register(registry, "api.football.quota.limit", "day", ApiFootballQuota.Snapshot::dayLimit);
        register(registry, "api.football.quota.remaining", "minute", ApiFootballQuota.Snapshot::minuteRemaining);
        register(registry, "api.football.quota.limit", "minute", ApiFootballQuota.Snapshot::minuteLimit);
    }

    private void register(MeterRegistry registry, String name, String window,
                          Function<ApiFootballQuota.Snapshot, Integer> value) {
        Gauge.builder(name, quota, q -> q.latest().map(value).map(Integer::doubleValue).orElse(Double.NaN))
                .description("Requests API-Football reported in its last response headers")
                .tag("window", window)
                .register(registry);
    }
}
