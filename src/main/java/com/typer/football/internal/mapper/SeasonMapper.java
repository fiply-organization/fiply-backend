package com.typer.football.internal.mapper;

import com.typer.football.internal.client.dto.league.SeasonDto;
import com.typer.football.internal.domain.League;
import com.typer.football.internal.domain.Season;
import org.springframework.stereotype.Component;

@Component
public class SeasonMapper {

    public Season toEntity(League league, SeasonDto dto) {
        return Season.fromApi(league, dto.year(), dto.start(), dto.end(), Boolean.TRUE.equals(dto.current()));
    }

    public void update(Season season, SeasonDto dto) {
        season.updateFromApi(dto.start(), dto.end(), Boolean.TRUE.equals(dto.current()));
    }
}
