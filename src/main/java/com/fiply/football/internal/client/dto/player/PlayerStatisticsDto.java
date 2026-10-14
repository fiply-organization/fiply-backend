package com.fiply.football.internal.client.dto.player;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fiply.football.internal.client.dto.common.LeagueRef;
import com.fiply.football.internal.client.dto.common.TeamRef;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PlayerStatisticsDto(Player player, List<Statistics> statistics) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Player(Long id, String name, String photo) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Statistics(TeamRef team, LeagueRef league, Games games, Goals goals, Cards cards) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Games(Integer appearences, Integer lineups, Integer minutes, Integer number, String position) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Goals(Integer total, Integer conceded, Integer assists, Integer saves) {
        }

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Cards(Integer yellow, Integer red) {
        }
    }
}
