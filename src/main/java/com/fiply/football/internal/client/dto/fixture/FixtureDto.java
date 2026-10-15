package com.fiply.football.internal.client.dto.fixture;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fiply.football.internal.client.dto.common.GoalsDto;
import com.fiply.football.internal.client.dto.common.LeagueRef;
import com.fiply.football.internal.client.dto.common.ScoreDto;

import java.time.OffsetDateTime;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record FixtureDto(
        Fixture fixture,
        LeagueRef league,
        Teams teams,
        GoalsDto goals,
        ScoreDto score,
        List<FixtureEventDto> events,
        List<LineupDto> lineups,
        List<FixtureStatisticsDto> statistics
) {

    public FixtureDto(Fixture fixture, LeagueRef league, Teams teams, GoalsDto goals, ScoreDto score) {
        this(fixture, league, teams, goals, score, null);
    }

    public FixtureDto(Fixture fixture, LeagueRef league, Teams teams, GoalsDto goals, ScoreDto score,
                      List<FixtureEventDto> events) {
        this(fixture, league, teams, goals, score, events, null, null);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Fixture(Long id, OffsetDateTime date, Status status) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Status(@JsonProperty("short") String shortStatus, Integer elapsed, Integer extra) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Teams(Team home, Team away) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Team(Long id, String name, String logo, Boolean winner) {
    }
}
