package com.fiply.football.internal.mapper;

import com.fiply.football.internal.client.dto.team.TeamDto;
import com.fiply.football.internal.domain.Team;
import org.springframework.stereotype.Component;

@Component
public class TeamMapper {

    public Team toEntity(TeamDto dto) {
        return Team.fromApi(dto.team().id(), dto.team().name(), dto.team().code(), dto.team().logo(),
                dto.team().national());
    }

    public void update(Team team, TeamDto dto) {
        team.updateFromApi(dto.team().name(), dto.team().code(), dto.team().logo(), dto.team().national());
    }
}
