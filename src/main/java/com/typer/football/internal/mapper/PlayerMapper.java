package com.typer.football.internal.mapper;

import com.typer.football.internal.client.dto.player.SquadDto;
import com.typer.football.internal.domain.Player;
import com.typer.football.internal.domain.Team;
import org.springframework.stereotype.Component;

@Component
public class PlayerMapper {

    public Player toEntity(SquadDto.SquadPlayer dto, Team team) {
        return Player.fromApi(dto.id(), dto.name(), dto.position(), dto.number(), dto.photo(), team);
    }

    public void update(Player player, SquadDto.SquadPlayer dto, Team team) {
        player.updateFromApi(dto.name(), dto.position(), dto.number(), dto.photo(), team);
    }
}
