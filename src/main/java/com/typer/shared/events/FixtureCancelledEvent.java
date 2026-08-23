package com.typer.shared.events;

import java.time.Instant;

public record FixtureCancelledEvent(long fixtureApiId, Instant occurredAt) {
}
