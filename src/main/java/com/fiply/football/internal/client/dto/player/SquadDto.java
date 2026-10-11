package com.fiply.football.internal.client.dto.player;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fiply.football.internal.client.dto.common.TeamRef;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SquadDto(TeamRef team, List<SquadPlayer> players) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SquadPlayer(
            Long id,
            String name,
            Integer age,
            Integer number,
            String position,
            String photo
    ) {
    }
}
