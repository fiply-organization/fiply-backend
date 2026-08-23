package com.typer.shared.events;

import java.time.Instant;

public record FixtureFinishedEvent(long fixtureApiId, Instant occurredAt) {
}
