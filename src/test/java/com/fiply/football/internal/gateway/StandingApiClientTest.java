package com.fiply.football.internal.gateway;

import com.fiply.football.internal.client.ApiFootballClient;
import com.fiply.football.internal.client.dto.common.TeamRef;
import com.fiply.football.internal.client.dto.standing.StandingsResponseDto;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StandingApiClientTest {

    private final ApiFootballClient client = mock(ApiFootballClient.class);
    private final StandingApiClient standingApiClient = new StandingApiClient(client);

    @Test
    void standingsByLeagueSeason_keepsEveryTeamInItsGroupAndDropsTheTableRankingTheThirds() {
        List<StandingsResponseDto.Standing> groupA = List.of(
                row(1, 1L, "Group A", "Round of 32"),
                row(2, 2L, "Group A", "Round of 32"),
                row(3, 3L, "Group A", "Round of 32"));
        List<StandingsResponseDto.Standing> groupB = List.of(
                row(1, 4L, "Group B", "Round of 32"),
                row(2, 5L, "Group B", "Round of 32"),
                row(3, 6L, "Group B", null));
        List<StandingsResponseDto.Standing> thirds = List.of(
                row(1, 3L, "Group Stage", "Round of 32"),
                row(2, 6L, "Group Stage", null));
        StandingsResponseDto response = new StandingsResponseDto(new StandingsResponseDto.League(
                1L, "World Cup", "World", null, null, 2026, List.of(groupA, groupB, thirds)));
        when(client.getAllPages(eq("/standings"), any(), any())).thenReturn(List.of(response));

        List<StandingsResponseDto.Standing> rows = standingApiClient.standingsByLeagueSeason(1L, 2026);

        assertThat(rows).extracting(StandingsResponseDto.Standing::group)
                .as("the ranking of the thirds came last and would have moved those teams out of their groups")
                .containsExactly("Group A", "Group A", "Group A", "Group B", "Group B", "Group B");
        assertThat(rows).extracting(standing -> standing.team().id()).containsExactly(1L, 2L, 3L, 4L, 5L, 6L);
    }

    private static StandingsResponseDto.Standing row(int rank, long teamApiId, String group, String description) {
        return new StandingsResponseDto.Standing(rank, new TeamRef(teamApiId, "Team " + teamApiId, null), 0, 0,
                group, null, null, description, null, null, null, null);
    }
}
