package com.fiply.moderation.internal.domain;

import java.util.UUID;

public record ReportCount(UUID reportedId, long reports) {
}
