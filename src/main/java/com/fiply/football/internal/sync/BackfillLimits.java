package com.fiply.football.internal.sync;

public record BackfillLimits(int batch, int reserve) {

    public BackfillLimits overriddenBy(Integer batch, Integer reserve) {
        return new BackfillLimits(batch != null ? batch : this.batch, reserve != null ? reserve : this.reserve);
    }
}
