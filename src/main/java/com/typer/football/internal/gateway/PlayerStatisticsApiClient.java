package com.typer.football.internal.gateway;

import com.typer.football.internal.client.ApiFootballClient;
import com.typer.football.internal.client.ApiResponse;
import com.typer.football.internal.client.dto.player.PlayerStatisticsDto;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.util.List;

@Component
@RequiredArgsConstructor
public class PlayerStatisticsApiClient {

    private static final ParameterizedTypeReference<ApiResponse<List<PlayerStatisticsDto>>> RESPONSE_TYPE =
            new ParameterizedTypeReference<>() {
            };

    private final ApiFootballClient client;

    public List<PlayerStatisticsDto> playersByLeagueSeason(long leagueApiId, int seasonYear) {
        MultiValueMap<String, String> query = new LinkedMultiValueMap<>();
        query.add("league", String.valueOf(leagueApiId));
        query.add("season", String.valueOf(seasonYear));
        return client.getAllPages("/players", query, RESPONSE_TYPE);
    }
}
