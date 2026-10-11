package com.fiply.football.internal.client.dto.common;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ScoreDto(
        GoalsDto halftime,
        GoalsDto fulltime,
        GoalsDto extratime,
        GoalsDto penalty
) {
}
