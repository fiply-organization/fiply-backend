package com.typer.football.internal.gateway;

import com.typer.football.internal.client.ApiFootballClient;
import com.typer.football.internal.client.ApiResponse;
import com.typer.football.internal.client.dto.fixture.LineupDto;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.util.List;

@Component
@RequiredArgsConstructor
public class LineupApiClient {

    private static final ParameterizedTypeReference<ApiResponse<List<LineupDto>>> RESPONSE_TYPE =
            new ParameterizedTypeReference<>() {
            };

    private final ApiFootballClient client;

    public List<LineupDto> lineupsByFixture(long fixtureApiId) {
        MultiValueMap<String, String> query = new LinkedMultiValueMap<>();
        query.add("fixture", String.valueOf(fixtureApiId));
        List<LineupDto> lineups = client.get("/fixtures/lineups", query, RESPONSE_TYPE).response();
        return lineups != null ? lineups : List.of();
    }
}
