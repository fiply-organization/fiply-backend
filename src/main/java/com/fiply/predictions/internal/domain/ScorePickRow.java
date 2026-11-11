package com.fiply.predictions.internal.domain;

import java.util.UUID;

public record ScorePickRow(UUID userId, Integer home, Integer away) {
}
