package com.fiply.football.internal.client.dto.odds;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fiply.football.internal.client.dto.common.LeagueRef;

import java.time.OffsetDateTime;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OddsDto(
        LeagueRef league,
        Fixture fixture,
        OffsetDateTime update,
        List<Bookmaker> bookmakers
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Fixture(Long id, String timezone, OffsetDateTime date, Long timestamp) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Bookmaker(Integer id, String name, List<Bet> bets) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Bet(Integer id, String name, List<Value> values) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Value(Object value, String odd) {
    }
}
