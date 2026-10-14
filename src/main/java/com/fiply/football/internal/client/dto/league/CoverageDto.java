package com.fiply.football.internal.client.dto.league;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CoverageDto(Fixtures fixtures, Boolean standings, Boolean players, Boolean predictions) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Fixtures(
            Boolean lineups,
            @JsonProperty("statistics_fixtures") Boolean statisticsFixtures
    ) {
    }
}
