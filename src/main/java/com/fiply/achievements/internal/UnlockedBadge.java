package com.fiply.achievements.internal;

import java.time.OffsetDateTime;

public record UnlockedBadge(Achievement code, OffsetDateTime unlockedAt) {
}
