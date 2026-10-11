package com.fiply.football.internal.client.dto.odds;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BookmakerDto(Integer id, String name) {
}
