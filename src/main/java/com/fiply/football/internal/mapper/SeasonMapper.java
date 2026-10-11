package com.fiply.football.internal.mapper;

import com.fiply.football.internal.client.dto.league.CoverageDto;
import com.fiply.football.internal.client.dto.league.SeasonDto;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.Season;
import org.springframework.stereotype.Component;

@Component
public class SeasonMapper {

    public Season toEntity(League league, SeasonDto dto) {
        Season season = Season.fromApi(league, dto.year(), dto.start(), dto.end(), Boolean.TRUE.equals(dto.current()));
        applyCoverage(season, dto);
        return season;
    }

    public void update(Season season, SeasonDto dto) {
        season.updateFromApi(dto.start(), dto.end(), Boolean.TRUE.equals(dto.current()));
        applyCoverage(season, dto);
    }

    private void applyCoverage(Season season, SeasonDto dto) {
        CoverageDto coverage = dto.coverage();
        if (coverage == null) {
            return;
        }
        CoverageDto.Fixtures fixtures = coverage.fixtures();
        season.updateCoverage(
                fixtures == null ? null : fixtures.lineups(),
                fixtures == null ? null : fixtures.statisticsFixtures(),
                coverage.players(),
                coverage.standings(),
                coverage.predictions());
    }
}
