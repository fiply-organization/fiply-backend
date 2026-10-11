package com.fiply.shared.events;

import java.time.Instant;

public record FixtureResultCorrectedEvent(long fixtureApiId, Instant occurredAt) {
}
