package com.fiply.predictions.internal.domain;

import java.time.OffsetDateTime;

public record HistoryEntry(Long fixtureApiId, OffsetDateTime kickoffAt) {
}
