package com.typer.football.internal.client.dto.odds;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BetTypeDto(Integer id, String name) {
}
