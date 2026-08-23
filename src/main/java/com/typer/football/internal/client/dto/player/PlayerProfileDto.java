package com.typer.football.internal.client.dto.player;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.typer.football.internal.client.dto.common.BirthDto;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PlayerProfileDto(Player player) {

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
            Integer number,
            String position,
            String photo
    ) {
    }
}
