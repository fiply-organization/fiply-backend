package com.typer.football.internal.client.dto.player;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.typer.football.internal.client.dto.common.BirthDto;
import com.typer.football.internal.client.dto.common.LeagueRef;
import com.typer.football.internal.client.dto.common.TeamRef;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PlayerStatisticsDto(Player player, List<Statistics> statistics) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Player(
            Long id,
            String name,
            String firstname,
            String lastname,
            Integer age,
            BirthDto birth,
            String nationality,
            String height,
            String weight,
            Boolean injured,
            String photo
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Statistics(
            TeamRef team,
            LeagueRef league,
            Games games,
            Substitutes substitutes,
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
        public record Games(Integer appearences, Integer lineups, Integer minutes,
                            Integer number, String position, String rating, Boolean captain) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Substitutes(Integer in, Integer out, Integer bench) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Shots(Integer total, Integer on) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Goals(Integer total, Integer conceded, Integer assists, Integer saves) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Passes(Integer total, Integer key, Integer accuracy) {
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
        public record Cards(Integer yellow, Integer yellowred, Integer red) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Penalty(Integer won, Integer commited, Integer scored,
                              Integer missed, Integer saved) {
        }
    }
}
