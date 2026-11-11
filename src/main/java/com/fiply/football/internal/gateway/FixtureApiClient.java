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
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class FixtureApiClient {

    public static final int MAX_IDS_PER_REQUEST = 20;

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

    public Map<Long, FixtureDto> fixturesKeyedById(Collection<Long> fixtureApiIds) {
        return fixturesByIds(fixtureApiIds).stream()
                .filter(dto -> dto.fixture() != null && dto.fixture().id() != null)
                .collect(Collectors.toMap(dto -> dto.fixture().id(), Function.identity(), (first, second) -> first));
    }

    public static <T> List<List<T>> inBatches(List<T> items) {
        List<List<T>> batches = new ArrayList<>();
        for (int from = 0; from < items.size(); from += MAX_IDS_PER_REQUEST) {
            batches.add(items.subList(from, Math.min(from + MAX_IDS_PER_REQUEST, items.size())));
        }
        return batches;
    }

    public List<FixtureEventDto> eventsOfFetchedById(FixtureDto dto) {
        List<FixtureEventDto> carried = dto.events();
        if (carried != null && (!carried.isEmpty() || scoreless(dto))) {
            return carried;
        }
        return eventsByFixture(dto.fixture().id());
    }

    private static boolean scoreless(FixtureDto dto) {
        return dto.goals() != null && Integer.valueOf(0).equals(dto.goals().home())
                && Integer.valueOf(0).equals(dto.goals().away());
    }

    public List<FixtureEventDto> eventsByFixture(long fixtureApiId) {
        MultiValueMap<String, String> query = new LinkedMultiValueMap<>();
        query.add("fixture", String.valueOf(fixtureApiId));
        List<FixtureEventDto> events = client.get("/fixtures/events", query, EVENTS_TYPE).response();
        return events != null ? events : List.of();
    }
}
