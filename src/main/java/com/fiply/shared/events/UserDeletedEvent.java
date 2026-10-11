package com.fiply.shared.events;

import java.time.Instant;
import java.util.UUID;

public record UserDeletedEvent(UUID userId, Instant occurredAt) {
}
