package com.typer.football.internal.client.dto.fixture;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.typer.football.internal.client.dto.common.GoalsDto;
import com.typer.football.internal.client.dto.common.LeagueRef;
import com.typer.football.internal.client.dto.common.ScoreDto;
import com.typer.football.internal.client.dto.common.VenueDto;

import java.time.OffsetDateTime;

@JsonIgnoreProperties(ignoreUnknown = true)
public record FixtureDto(
        Fixture fixture,
        LeagueRef league,
        Teams teams,
        GoalsDto goals,
        ScoreDto score
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Fixture(
            Long id,
            String referee,
            String timezone,
            OffsetDateTime date,
            Long timestamp,
            Periods periods,
            VenueDto venue,
            Status status
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Periods(Long first, Long second) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Status(
            @JsonProperty("long") String longStatus,
            @JsonProperty("short") String shortStatus,
            Integer elapsed,
            Integer extra
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Teams(Team home, Team away) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Team(Long id, String name, String logo, Boolean winner) {
    }
}
