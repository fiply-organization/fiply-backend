package com.fiply.football.internal.client.dto.fixture;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record LineupDto(
        Team team,
        String formation,
        List<PlayerSlot> startXI,
        List<PlayerSlot> substitutes,
        Coach coach
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Team(Long id, String name, String logo) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PlayerSlot(Player player) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Player(Long id, String name, Integer number, String pos, String grid) {
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Coach(Long id, String name, String photo) {
    }
}
