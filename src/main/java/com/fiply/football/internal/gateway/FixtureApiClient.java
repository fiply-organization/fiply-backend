package com.fiply.football.internal.gateway;

import com.fiply.football.internal.client.ApiFootballClient;
import com.fiply.football.internal.client.ApiResponse;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.client.dto.fixture.FixtureEventDto;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class FixtureApiClient {

    private static final ParameterizedTypeReference<ApiResponse<List<FixtureDto>>> FIXTURES_TYPE =
            new ParameterizedTypeReference<>() {
            };
    private static final ParameterizedTypeReference<ApiResponse<List<FixtureEventDto>>> EVENTS_TYPE =
            new ParameterizedTypeReference<>() {
            };

    private final ApiFootballClient client;

    public List<FixtureDto> fixturesByLeagueSeasonRange(long leagueApiId, int seasonYear, LocalDate from, LocalDate to) {
        MultiValueMap<String, String> query = new LinkedMultiValueMap<>();
        query.add("league", String.valueOf(leagueApiId));
        query.add("season", String.valueOf(seasonYear));
        query.add("from", from.toString());
        query.add("to", to.toString());
        return client.getAllPages("/fixtures", query, FIXTURES_TYPE);
    }

    public List<FixtureDto> fixturesByLeagueSeason(long leagueApiId, int seasonYear) {
        MultiValueMap<String, String> query = new LinkedMultiValueMap<>();
        query.add("league", String.valueOf(leagueApiId));
        query.add("season", String.valueOf(seasonYear));
        return client.getAllPages("/fixtures", query, FIXTURES_TYPE);
    }

    public List<FixtureDto> fixturesByIds(Collection<Long> fixtureApiIds) {
        if (fixtureApiIds.isEmpty()) {
            return List.of();
        }
        MultiValueMap<String, String> query = new LinkedMultiValueMap<>();
        query.add("ids", fixtureApiIds.stream().map(String::valueOf).collect(Collectors.joining("-")));
        return client.getAllPages("/fixtures", query, FIXTURES_TYPE);
    }

    public List<FixtureEventDto> eventsByFixture(long fixtureApiId) {
        MultiValueMap<String, String> query = new LinkedMultiValueMap<>();
        query.add("fixture", String.valueOf(fixtureApiId));
        List<FixtureEventDto> events = client.get("/fixtures/events", query, EVENTS_TYPE).response();
        return events != null ? events : List.of();
    }
}
