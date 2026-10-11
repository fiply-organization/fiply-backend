package com.fiply.football.internal.gateway;

import com.fiply.football.internal.client.ApiFootballClient;
import com.fiply.football.internal.client.ApiResponse;
import com.fiply.football.internal.client.dto.player.SquadDto;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class SquadApiClient {

    private static final ParameterizedTypeReference<ApiResponse<List<SquadDto>>> RESPONSE_TYPE =
            new ParameterizedTypeReference<>() {
            };

    private final ApiFootballClient client;

    public Optional<SquadDto> squadByTeam(long teamApiId) {
        MultiValueMap<String, String> query = new LinkedMultiValueMap<>();
        query.add("team", String.valueOf(teamApiId));
        List<SquadDto> squads = client.get("/players/squads", query, RESPONSE_TYPE).response();
        if (squads == null || squads.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(squads.getFirst());
    }
}
