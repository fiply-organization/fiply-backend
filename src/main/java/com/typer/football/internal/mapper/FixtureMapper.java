package com.typer.football.internal.mapper;

import com.typer.football.FixtureStatus;
import com.typer.football.internal.client.dto.common.GoalsDto;
import com.typer.football.internal.client.dto.fixture.FixtureDto;
import com.typer.football.internal.domain.Fixture;
import com.typer.football.internal.domain.Season;
import com.typer.football.internal.domain.Team;
import org.springframework.stereotype.Component;

@Component
public class FixtureMapper {

    public Fixture toEntity(FixtureDto dto, Season season, Team homeTeam, Team awayTeam) {
        Fixture fixture = Fixture.fromApi(
                dto.fixture().id(),
                season,
                homeTeam,
                awayTeam,
                dto.fixture().date(),
                dto.league() != null ? dto.league().round() : null
        );
        update(fixture, dto);
        return fixture;
    }

    public void update(Fixture fixture, FixtureDto dto) {
        GoalsDto fulltime = dto.score() != null ? dto.score().fulltime() : null;
        fixture.updateFromApi(
                dto.fixture().date(),
                dto.league() != null ? dto.league().round() : null,
                dto.fixture().status().shortStatus(),
                FixtureStatus.fromShort(dto.fixture().status().shortStatus()),
                dto.fixture().status().elapsed(),
                dto.goals() != null ? dto.goals().home() : null,
                dto.goals() != null ? dto.goals().away() : null,
                fulltime != null ? fulltime.home() : null,
                fulltime != null ? fulltime.away() : null
        );
    }
}
