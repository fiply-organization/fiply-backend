package com.typer.football.internal.client.dto.odds;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.OffsetDateTime;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OddsLiveDto(
        Fixture fixture,
        League league,
        Teams teams,
        Status status,
        OffsetDateTime update,
        List<Bet> odds
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Fixture(Long id, LiveStatus status) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record LiveStatus(@com.fasterxml.jackson.annotation.JsonProperty("long") String longStatus,
                                 Integer elapsed, String seconds) {
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record League(Long id, Integer season) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Teams(Side home, Side away) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Side(Long id, Integer goals) {
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Status(Boolean stopped, Boolean blocked, Boolean finished) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Bet(Integer id, String name, List<Value> values) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Value(Object value, String odd, String handicap, Boolean main, Boolean suspended) {
    }
}
