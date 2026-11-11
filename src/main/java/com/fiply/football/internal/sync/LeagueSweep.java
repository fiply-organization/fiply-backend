package com.fiply.football.internal.sync;

import java.util.function.LongConsumer;

final class LeagueSweep {

    private LeagueSweep() {
    }

    static void run(FootballSyncProperties properties, String job, LongConsumer syncLeague) {
        if (!properties.isEnabled()) {
            return;
        }
        for (Long leagueApiId : properties.leagueApiIds()) {
            if (!SyncSteps.attempt(job, "league apiId=" + leagueApiId, () -> syncLeague.accept(leagueApiId))) {
                return;
            }
        }
    }
}
