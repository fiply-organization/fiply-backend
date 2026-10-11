package com.fiply.predictions.internal.domain;

import java.util.UUID;

public record UserPointsTotal(UUID userId, long totalPoints) {
}
