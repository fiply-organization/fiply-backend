package com.typer.shared.events;

import java.time.Instant;
import java.util.UUID;

public record UserPointsRecalculatedEvent(UUID userId, int totalPoints, Instant calculatedAt) {
}
