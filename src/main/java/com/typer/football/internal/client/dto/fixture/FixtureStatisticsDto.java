package com.typer.football.internal.client.dto.fixture;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.typer.football.internal.client.dto.common.TeamRef;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record FixtureStatisticsDto(TeamRef team, List<Statistic> statistics) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Statistic(String type, Object value) {
    }
}
