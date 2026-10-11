package com.fiply.shared.events;

import java.time.Instant;

public record FixtureKickedOffEvent(long fixtureApiId, Instant occurredAt) {
}
