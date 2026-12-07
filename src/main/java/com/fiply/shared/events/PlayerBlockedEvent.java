package com.fiply.shared.events;

import java.time.OffsetDateTime;
import java.util.UUID;

public record PlayerBlockedEvent(UUID blockerId, UUID blockedId, OffsetDateTime at) {
}
