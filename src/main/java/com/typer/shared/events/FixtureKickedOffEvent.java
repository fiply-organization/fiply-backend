package com.typer.shared.events;

import java.time.Instant;

public record FixtureKickedOffEvent(long fixtureApiId, Instant occurredAt) {
}
