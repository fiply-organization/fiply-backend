package com.fiply.football.internal.sync;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

@ConfigurationProperties(prefix = "football.sync")
public record FootballSyncProperties(
        Boolean enabled,
        List<Long> leagueApiIds,
        Duration correctionWindow,
        Duration livePollWindow,
        Duration lineupBackfillWindow,
        Integer lineupBackfillBatch
) {

    public FootballSyncProperties {
        if (enabled == null) {
            enabled = true;
        }
        leagueApiIds = leagueApiIds == null ? List.of() : List.copyOf(leagueApiIds);
        if (correctionWindow == null) {
            correctionWindow = Duration.ofHours(2);
        }
        if (livePollWindow == null) {
            livePollWindow = Duration.ofHours(6);
        }
        if (lineupBackfillWindow == null || lineupBackfillWindow.isNegative()) {
            lineupBackfillWindow = Duration.ofDays(3);
        }
        if (lineupBackfillBatch == null || lineupBackfillBatch < 1) {
            lineupBackfillBatch = 20;
        }
    }

    public boolean isEnabled() {
        return Boolean.TRUE.equals(enabled);
    }
}
