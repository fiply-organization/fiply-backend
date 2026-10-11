package com.fiply.shared.events;

import java.time.Instant;

public record FixtureScoreChangedEvent(long fixtureApiId, Instant occurredAt) {
}
