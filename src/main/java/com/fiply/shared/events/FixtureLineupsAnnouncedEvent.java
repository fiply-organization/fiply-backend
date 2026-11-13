package com.fiply.shared.events;

import java.time.Instant;

public record FixtureLineupsAnnouncedEvent(long fixtureApiId, Instant occurredAt) {
}
