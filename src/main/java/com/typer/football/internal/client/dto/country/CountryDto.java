package com.typer.football.internal.client.dto.country;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CountryDto(String name, String code, String flag) {
}
