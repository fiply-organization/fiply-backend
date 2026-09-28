package com.typer.shared.events;

import java.time.Instant;

public record FixturePostponedEvent(long fixtureApiId, Instant occurredAt) {
}
