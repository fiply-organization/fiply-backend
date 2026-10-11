package com.fiply.football.internal.client.dto.fixture;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fiply.football.internal.client.dto.common.PlayerRef;
import com.fiply.football.internal.client.dto.common.TeamRef;

@JsonIgnoreProperties(ignoreUnknown = true)
public record FixtureEventDto(
        Time time,
        TeamRef team,
        PlayerRef player,
        PlayerRef assist,
        String type,
        String detail,
        String comments
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Time(Integer elapsed, Integer extra) {
    }
}
