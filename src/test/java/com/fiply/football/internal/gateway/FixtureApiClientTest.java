package com.fiply.football.internal.gateway;

import com.fiply.football.internal.client.ApiFootballClient;
import com.fiply.football.internal.client.ApiResponse;
import com.fiply.football.internal.client.dto.common.GoalsDto;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.client.dto.fixture.FixtureEventDto;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class FixtureApiClientTest {

    private static final FixtureEventDto GOAL = new FixtureEventDto(new FixtureEventDto.Time(12, null), null, null,
            null, "Goal", "Normal Goal", null);

    private final ApiFootballClient client = mock(ApiFootballClient.class);
    private final FixtureApiClient fixtureApiClient = new FixtureApiClient(client);

    @Test
    void theEventsAnIdsAnswerCarriesSaveASecondRequest() {
        assertThat(fixtureApiClient.eventsOfFetchedById(finished(1, 0, List.of(GOAL)))).containsExactly(GOAL);
        assertThat(fixtureApiClient.eventsOfFetchedById(finished(0, 0, List.of())))
                .as("a goalless draw may truly have nothing to list")
                .isEmpty();

        verify(client, never()).get(eq("/fixtures/events"), any(), any());
    }

    @Test
    void aScoreWithoutEventsAsksForThemSeparately() {
        doReturn(ApiResponse.empty("/fixtures/events")).when(client).get(eq("/fixtures/events"), any(), any());

        fixtureApiClient.eventsOfFetchedById(finished(2, 1, List.of()));
        fixtureApiClient.eventsOfFetchedById(finished(1, 0, null));

        verify(client, times(2)).get(eq("/fixtures/events"), any(), any());
    }

    private static FixtureDto finished(int home, int away, List<FixtureEventDto> events) {
        return new FixtureDto(new FixtureDto.Fixture(77L, null, null), null, null, new GoalsDto(home, away), null,
                events);
    }
}
