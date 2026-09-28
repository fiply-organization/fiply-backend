package com.typer.shared.events;

import java.time.Instant;

public record FixtureReopenedEvent(long fixtureApiId, Instant occurredAt) {
}
