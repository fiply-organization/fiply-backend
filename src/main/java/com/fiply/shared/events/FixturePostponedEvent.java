package com.fiply.shared.events;

import java.time.Instant;

public record FixturePostponedEvent(long fixtureApiId, Instant occurredAt) {
}
