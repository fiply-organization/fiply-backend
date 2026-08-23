package com.typer.football.internal.client.dto.common;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record GoalsDto(Integer home, Integer away) {
}
