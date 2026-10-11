package com.fiply.predictions.internal;

import java.util.Map;
import java.util.UUID;

record FixtureSettled(long fixtureApiId, Map<UUID, Settlement> byUser) {

    record Settlement(int points, boolean everythingVoided) {
    }
}
