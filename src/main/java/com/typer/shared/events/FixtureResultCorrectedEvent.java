package com.typer.shared.events;

import java.time.Instant;

public record FixtureResultCorrectedEvent(long fixtureApiId, Instant occurredAt) {
}
