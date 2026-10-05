package com.typer.predictions.internal;

import java.util.Set;
import java.util.UUID;

record FixturePostponementDetected(long fixtureApiId, String homeTeam, String awayTeam, Set<UUID> bettors) {
}
