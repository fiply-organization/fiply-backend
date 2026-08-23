package com.typer.football.internal.client.dto.common;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record LeagueRef(
        Long id,
        String name,
        String country,
        String logo,
        String flag,
        Integer season,
        String round
) {
}
