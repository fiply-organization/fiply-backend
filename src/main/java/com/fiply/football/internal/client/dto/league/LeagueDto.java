package com.fiply.football.internal.client.dto.league;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fiply.football.internal.client.dto.country.CountryDto;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record LeagueDto(
        League league,
        CountryDto country,
        List<SeasonDto> seasons
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record League(Long id, String name, String type, String logo) {
    }
}
