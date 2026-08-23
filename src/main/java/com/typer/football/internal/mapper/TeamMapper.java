package com.typer.football.internal.mapper;

import com.typer.football.internal.client.dto.team.TeamDto;
import com.typer.football.internal.domain.Team;
import org.springframework.stereotype.Component;

@Component
public class TeamMapper {

    public Team toEntity(TeamDto dto) {
        return Team.fromApi(dto.team().id(), dto.team().name(), dto.team().code(), dto.team().logo());
    }

    public void update(Team team, TeamDto dto) {
        team.updateFromApi(dto.team().name(), dto.team().code(), dto.team().logo());
    }
}
