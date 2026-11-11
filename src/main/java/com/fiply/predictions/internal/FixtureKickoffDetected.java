package com.fiply.predictions.internal;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

record FixtureKickoffDetected(long fixtureApiId, String homeTeam, String awayTeam, Set<UUID> bettors,
                              Map<UUID, ScorePick> scorePicks) {

    record ScorePick(int home, int away) {
    }
}
