package com.fiply.football.internal.client.dto.odds;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.OffsetDateTime;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OddsMappingDto(League league, Fixture fixture, OffsetDateTime update) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record League(Long id, Integer season) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Fixture(Long id, OffsetDateTime date, Long timestamp) {
    }
}
