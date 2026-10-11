package com.fiply.football.internal.client.dto.common;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDate;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BirthDto(LocalDate date, String place, String country) {
}
