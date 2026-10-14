package com.fiply.football.internal.client.dto.team;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TeamDto(Team team) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Team(Long id, String name, String code, Boolean national, String logo) {
    }
}
