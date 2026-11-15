package com.fiply.football.internal.client.dto.fixture;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.jspecify.annotations.Nullable;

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
    public record Team(Long id, String name, String logo, Colors colors) {

        public Team(Long id, String name, String logo) {
            this(id, name, logo, null);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Colors(Kit player, Kit goalkeeper) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Kit(String primary, String number, String border) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PlayerSlot(Player player) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Player(Long id, String name, Integer number, String pos, String grid) {
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Coach(Long id, @Nullable String name, @Nullable String photo) {
    }
}
