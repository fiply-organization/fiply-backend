package com.typer.shared.events;

import java.time.Instant;

public record FixtureRescheduledEvent(long fixtureApiId, Instant occurredAt) {
}
