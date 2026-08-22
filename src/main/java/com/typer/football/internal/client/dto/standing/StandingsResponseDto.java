package com.typer.football.internal.client.dto.standing;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.typer.football.internal.client.dto.common.TeamRef;

import java.time.OffsetDateTime;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record StandingsResponseDto(League league) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record League(
            Long id,
            String name,
            String country,
            String logo,
            String flag,
            Integer season,
            List<List<Standing>> standings
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Standing(
            Integer rank,
            TeamRef team,
            Integer points,
            Integer goalsDiff,
            String group,
            String form,
            String status,
            String description,
            Stats all,
            Stats home,
            Stats away,
            OffsetDateTime update
    ) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Stats(Integer played, Integer win, Integer draw, Integer lose, Goals goals) {

            @JsonIgnoreProperties(ignoreUnknown = true)
            public record Goals(@com.fasterxml.jackson.annotation.JsonProperty("for") Integer forGoals,
                                Integer against) {
            }
        }
    }
}
