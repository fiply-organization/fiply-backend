package com.typer.football.internal.mapper;

import com.typer.football.internal.client.dto.country.CountryDto;
import com.typer.football.internal.client.dto.league.LeagueDto;
import com.typer.football.internal.domain.League;
import org.springframework.stereotype.Component;

@Component
public class LeagueMapper {

    private static final String FALLBACK_COUNTRY = "World";

    public League toEntity(LeagueDto dto) {
        CountryDto country = dto.country();
        return League.fromApi(
                dto.league().id(),
                dto.league().name(),
                dto.league().type(),
                dto.league().logo(),
                countryName(country),
                country != null ? country.code() : null,
                country != null ? country.flag() : null
        );
    }

    public void update(League league, LeagueDto dto) {
        CountryDto country = dto.country();
        league.updateFromApi(
                dto.league().name(),
                dto.league().type(),
                dto.league().logo(),
                countryName(country),
                country != null ? country.code() : null,
                country != null ? country.flag() : null
        );
    }

    private String countryName(CountryDto country) {
        if (country == null || country.name() == null || country.name().isBlank()) {
            return FALLBACK_COUNTRY;
        }
        return country.name();
    }
}
