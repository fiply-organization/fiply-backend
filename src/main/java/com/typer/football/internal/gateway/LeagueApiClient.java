package com.typer.football.internal.gateway;

import com.typer.football.internal.client.ApiFootballClient;
import com.typer.football.internal.client.ApiResponse;
import com.typer.football.internal.client.dto.league.LeagueDto;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class LeagueApiClient {

    private static final ParameterizedTypeReference<ApiResponse<List<LeagueDto>>> RESPONSE_TYPE =
            new ParameterizedTypeReference<>() {
            };

    private final ApiFootballClient client;

    public Optional<LeagueDto> leagueById(long leagueApiId) {
        MultiValueMap<String, String> query = new LinkedMultiValueMap<>();
        query.add("id", String.valueOf(leagueApiId));
        List<LeagueDto> leagues = client.get("/leagues", query, RESPONSE_TYPE).response();
        if (leagues == null || leagues.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(leagues.getFirst());
    }
}
