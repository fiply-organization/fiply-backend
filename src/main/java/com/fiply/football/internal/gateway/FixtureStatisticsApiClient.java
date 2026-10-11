package com.fiply.football.internal.gateway;

import com.fiply.football.internal.client.ApiFootballClient;
import com.fiply.football.internal.client.ApiResponse;
import com.fiply.football.internal.client.dto.fixture.FixtureStatisticsDto;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.util.List;

@Component
@RequiredArgsConstructor
public class FixtureStatisticsApiClient {

    private static final ParameterizedTypeReference<ApiResponse<List<FixtureStatisticsDto>>> RESPONSE_TYPE =
            new ParameterizedTypeReference<>() {
            };

    private final ApiFootballClient client;

    public List<FixtureStatisticsDto> statisticsByFixture(long fixtureApiId) {
        MultiValueMap<String, String> query = new LinkedMultiValueMap<>();
        query.add("fixture", String.valueOf(fixtureApiId));
        List<FixtureStatisticsDto> statistics = client.get("/fixtures/statistics", query, RESPONSE_TYPE).response();
        return statistics != null ? statistics : List.of();
    }
}
