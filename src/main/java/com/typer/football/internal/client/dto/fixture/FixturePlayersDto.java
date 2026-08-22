package com.typer.football.internal.client.dto.fixture;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.typer.football.internal.client.dto.common.PlayerRef;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record FixturePlayersDto(Team team, List<PlayerEntry> players) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Team(Long id, String name, String logo) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PlayerEntry(PlayerRef player, List<Statistics> statistics) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Statistics(
            Games games,
            Integer offsides,
            Shots shots,
            Goals goals,
            Passes passes,
            Tackles tackles,
            Duels duels,
            Dribbles dribbles,
            Fouls fouls,
            Cards cards,
            Penalty penalty
    ) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Games(Integer minutes, Integer number, String position,
                            String rating, Boolean captain, Boolean substitute) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Shots(Integer total, Integer on) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Goals(Integer total, Integer conceded, Integer assists, Integer saves) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Passes(Integer total, Integer key, String accuracy) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Tackles(Integer total, Integer blocks, Integer interceptions) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Duels(Integer total, Integer won) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Dribbles(Integer attempts, Integer success, Integer past) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Fouls(Integer drawn, Integer committed) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Cards(Integer yellow, Integer red) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Penalty(Integer won, Integer commited, Integer scored,
                              Integer missed, Integer saved) {
        }
    }
}
