package com.fiply.shared.events;

import java.time.Instant;

public record FixtureCancelledEvent(long fixtureApiId, Instant occurredAt) {
}
