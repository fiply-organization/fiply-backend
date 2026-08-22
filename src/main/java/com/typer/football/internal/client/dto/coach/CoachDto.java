package com.typer.football.internal.client.dto.coach;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.typer.football.internal.client.dto.common.BirthDto;
import com.typer.football.internal.client.dto.common.TeamRef;

import java.time.LocalDate;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CoachDto(
        Long id,
        String name,
        String firstname,
        String lastname,
        Integer age,
        BirthDto birth,
        String nationality,
        String height,
        String weight,
        String photo,
        TeamRef team,
        List<Career> career
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Career(TeamRef team, LocalDate start, LocalDate end) {
    }
}
