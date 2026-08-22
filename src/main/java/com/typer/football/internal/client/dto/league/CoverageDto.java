package com.typer.football.internal.client.dto.league;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CoverageDto(
        Fixtures fixtures,
        Boolean standings,
        Boolean players,
        @JsonProperty("top_scorers") Boolean topScorers,
        @JsonProperty("top_assists") Boolean topAssists,
        @JsonProperty("top_cards") Boolean topCards,
        Boolean injuries,
        Boolean predictions,
        Boolean odds
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Fixtures(
            Boolean events,
            Boolean lineups,
            @JsonProperty("statistics_fixtures") Boolean statisticsFixtures,
            @JsonProperty("statistics_players") Boolean statisticsPlayers
    ) {
    }
}
