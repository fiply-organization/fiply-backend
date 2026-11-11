package com.fiply.predictions.internal;

import java.util.Set;
import java.util.UUID;

record FixtureGoalDetected(long fixtureApiId, String goalsHome, String goalsAway, String homeTeam, String awayTeam,
                           Set<UUID> bettors, GoalMoment goal) {
}
