package com.fiply.football.internal.gateway;

import com.fiply.football.internal.client.ApiFootballClient;
import com.fiply.football.internal.client.ApiResponse;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.domain.TeamPair;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.util.List;

@Component
@RequiredArgsConstructor
public class HeadToHeadApiClient {

    private static final ParameterizedTypeReference<ApiResponse<List<FixtureDto>>> FIXTURES_TYPE =
            new ParameterizedTypeReference<>() {
            };

    private final ApiFootballClient client;

    public List<FixtureDto> lastMeetings(TeamPair teams, int last) {
        MultiValueMap<String, String> query = new LinkedMultiValueMap<>();
        query.add("h2h", teams.providerKey());
        query.add("last", String.valueOf(last));
        return client.getAllPages("/fixtures/headtohead", query, FIXTURES_TYPE);
    }
}
