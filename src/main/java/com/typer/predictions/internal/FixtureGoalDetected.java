package com.typer.predictions.internal;

import java.util.Set;
import java.util.UUID;

record FixtureGoalDetected(long fixtureApiId, String goalsHome, String goalsAway, Set<UUID> bettors) {
}
