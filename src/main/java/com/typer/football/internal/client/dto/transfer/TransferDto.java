package com.typer.football.internal.client.dto.transfer;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.typer.football.internal.client.dto.common.PlayerRef;
import com.typer.football.internal.client.dto.common.TeamRef;

import java.time.LocalDate;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TransferDto(PlayerRef player, String update, List<Transfer> transfers) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Transfer(LocalDate date, String type, Teams teams) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Teams(TeamRef in, TeamRef out) {
        }
    }
}
