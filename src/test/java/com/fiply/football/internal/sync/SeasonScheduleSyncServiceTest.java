package com.fiply.football.internal.sync;

import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonRepository;
import com.fiply.football.internal.gateway.FixtureApiClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SeasonScheduleSyncServiceTest {

    private static final long LEAGUE_API_ID = 1L;

    @Mock
    FixtureApiClient fixtureApiClient;

    @Mock
    SeasonRepository seasonRepository;

    @Mock
    FixtureSyncWriter writer;

    @Mock
    SeasonProgress seasonProgress;

    private SeasonScheduleSyncService service() {
        return new SeasonScheduleSyncService(new FootballSyncProperties(true, List.of(LEAGUE_API_ID),
                Duration.ofHours(2), Duration.ofHours(6), Duration.ofDays(3), 20),
                fixtureApiClient, seasonRepository, writer, seasonProgress);
    }

    private Season currentSeason() {
        Season season = Season.fromApi(League.fromApi(LEAGUE_API_ID, "World Cup", "Cup", null, "World", null, null),
                2026, null, null, true);
        when(seasonRepository.findByLeague_ApiIdAndCurrentTrue(LEAGUE_API_ID)).thenReturn(Optional.of(season));
        return season;
    }

    @Test
    void theScheduleOfAFinishedSeasonIsNotAskedForAgain() {
        Season season = currentSeason();
        when(seasonProgress.concluded(season)).thenReturn(true);

        service().syncSeasonSchedule();

        verify(fixtureApiClient, never()).fixturesByLeagueSeason(anyLong(), anyInt());
    }

    @Test
    void theScheduleOfASeasonStillInPlayIsRefreshed() {
        Season season = currentSeason();
        when(seasonProgress.concluded(season)).thenReturn(false);
        when(fixtureApiClient.fixturesByLeagueSeason(LEAGUE_API_ID, 2026)).thenReturn(List.of());

        service().syncSeasonSchedule();

        verify(fixtureApiClient).fixturesByLeagueSeason(LEAGUE_API_ID, 2026);
    }
}
