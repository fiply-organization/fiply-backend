package com.fiply.football.internal.gateway;

import com.fiply.football.internal.client.ApiFootballClient;
import com.fiply.football.internal.client.ApiResponse;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.util.List;

@Component
@RequiredArgsConstructor
public class TeamFormApiClient {

    private static final ParameterizedTypeReference<ApiResponse<List<FixtureDto>>> FIXTURES_TYPE =
            new ParameterizedTypeReference<>() {
            };

    private final ApiFootballClient client;

    public List<FixtureDto> lastMatches(long teamApiId, int last) {
        MultiValueMap<String, String> query = new LinkedMultiValueMap<>();
        query.add("team", String.valueOf(teamApiId));
        query.add("last", String.valueOf(last));
        return client.getAllPages("/fixtures", query, FIXTURES_TYPE);
    }
}
