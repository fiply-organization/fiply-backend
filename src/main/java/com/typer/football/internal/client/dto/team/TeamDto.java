package com.typer.football.internal.client.dto.team;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.typer.football.internal.client.dto.common.VenueDto;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TeamDto(Team team, VenueDto venue) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Team(
            Long id,
            String name,
            String code,
            String country,
            Integer founded,
            Boolean national,
            String logo
    ) {
    }
}
