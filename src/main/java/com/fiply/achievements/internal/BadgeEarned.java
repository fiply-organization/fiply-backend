package com.fiply.achievements.internal;

import java.time.YearMonth;
import java.util.UUID;

record BadgeEarned(UUID userId, YearMonth month) {
}
