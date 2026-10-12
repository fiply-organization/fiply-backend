package com.fiply.football.internal.gateway;

import com.fiply.football.internal.client.ApiFootballClient;
import com.fiply.football.internal.client.ApiResponse;
import com.fiply.football.internal.client.dto.standing.StandingsResponseDto;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class StandingApiClient {

    private static final ParameterizedTypeReference<ApiResponse<List<StandingsResponseDto>>> RESPONSE_TYPE =
            new ParameterizedTypeReference<>() {
            };

    private final ApiFootballClient client;

    public List<StandingsResponseDto.Standing> standingsByLeagueSeason(long leagueApiId, int seasonYear) {
        MultiValueMap<String, String> query = new LinkedMultiValueMap<>();
        query.add("league", String.valueOf(leagueApiId));
        query.add("season", String.valueOf(seasonYear));
        return client.getAllPages("/standings", query, RESPONSE_TYPE).stream()
                .map(StandingsResponseDto::league)
                .filter(league -> league != null && league.standings() != null)
                .flatMap(league -> league.standings().stream())
                .filter(Objects::nonNull)
                .flatMap(List::stream)
                .filter(standing -> standing != null && standing.team() != null && standing.team().id() != null)
                .collect(Collectors.toMap(standing -> standing.team().id(), Function.identity(),
                        (group, crossGroupRanking) -> group, LinkedHashMap::new))
                .values().stream()
                .toList();
    }
}
