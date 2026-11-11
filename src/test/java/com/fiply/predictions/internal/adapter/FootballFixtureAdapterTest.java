package com.fiply.predictions.internal.adapter;

import com.fiply.football.FixtureInfo;
import com.fiply.football.FixtureStatus;
import com.fiply.football.FootballApi;
import com.fiply.football.TeamInfo;
import com.fiply.predictions.internal.port.FixturePort;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FootballFixtureAdapterTest {

    private static final LocalDate DAY = LocalDate.parse("2026-11-14");
    private static final ZoneId WARSAW = ZoneId.of("Europe/Warsaw");

    private final FootballApi footballApi = mock(FootballApi.class);
    private final FootballFixtureAdapter adapter = new FootballFixtureAdapter(footballApi);

    @Test
    void oneLeaguesDayIsCutFromTheCachedListOfTheWholeDay() {
        when(footballApi.fixtures(DAY, WARSAW)).thenReturn(List.of(fixture(1L, 106L), fixture(2L, 39L),
                fixture(3L, 106L)));

        assertThat(adapter.listFixtures(106L, DAY, WARSAW)).extracting(FixturePort.FixtureListItem::apiId)
                .containsExactly(1L, 3L);
    }

    private static FixtureInfo fixture(long apiId, long leagueApiId) {
        TeamInfo team = new TeamInfo(apiId * 10, "Team", "TEA", "logo", null);
        return new FixtureInfo(apiId, leagueApiId, 2026, OffsetDateTime.parse("2026-11-14T15:00:00Z"), DAY,
                FixtureStatus.UPCOMING, null, team, team, null, null, "Regular Season - 15", null, null, false, null,
                null);
    }
}
