package com.fiply.football.internal.client.dto.league;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDate;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SeasonDto(
        Integer year,
        LocalDate start,
        LocalDate end,
        Boolean current,
        CoverageDto coverage
) {
}
