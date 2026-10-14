package com.fiply.predictions.internal.domain;

import java.util.UUID;

public record UserSeasonPoints(UUID userId, Long leagueApiId, Integer seasonYear, Long points) {
}
