package com.fiply.predictions.internal;

import java.util.Set;
import java.util.UUID;

record FixtureKickoffDetected(long fixtureApiId, String homeTeam, String awayTeam, Set<UUID> bettors) {
}
