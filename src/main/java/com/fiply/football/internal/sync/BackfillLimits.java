package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.config.ApiFootballQuota;

public record BackfillLimits(int batch, int reserve) {

    public BackfillLimits overriddenBy(Integer batch, Integer reserve) {
        return new BackfillLimits(batch != null ? batch : this.batch, reserve != null ? reserve : this.reserve);
    }

    public int spareRequests(ApiFootballQuota quota) {
        return quota.latest()
                .map(ApiFootballQuota.Snapshot::dayRemaining)
                .map(remaining -> remaining - reserve)
                .orElse(batch);
    }
}
