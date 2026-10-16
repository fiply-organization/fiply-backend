package com.fiply.football.internal.sync;

import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.PlayerStatisticRepository;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonRepository;
import com.fiply.football.internal.gateway.PlayerStatisticsApiClient;
import com.fiply.football.internal.gateway.StandingApiClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CoverageGatingTest {

    private static final long LEAGUE_API_ID = 1001L;

    @Mock
    SeasonRepository seasonRepository;

    @Mock
    FixtureRepository fixtureRepository;

    @Mock
    StandingApiClient standingApiClient;

    @Mock
    StandingSyncWriter standingWriter;

    @Mock
    PlayerStatisticsApiClient playerStatisticsApiClient;

    @Mock
    PlayerStatisticsSyncWriter playerStatisticsWriter;

    @Mock
    PlayerStatisticRepository playerStatisticRepository;

    @Mock
    SeasonProgress seasonProgress;

    private static FootballSyncProperties properties() {
        return new FootballSyncProperties(true, List.of(LEAGUE_API_ID),
                Duration.ofHours(2), Duration.ofHours(6), Duration.ofDays(3), 20);
    }

    private Season season(boolean coversStandings, boolean coversPlayers) {
        League league = League.fromApi(LEAGUE_API_ID, "League", "League", null, "Testland", null, null);
        Season season = Season.fromApi(league, 2026, null, null, true);
        season.updateCoverage(true, true, coversPlayers, coversStandings, true);
        return season;
    }

    private void givenSeason(Season season) {
        when(seasonRepository.findByLeague_ApiIdAndCurrentTrue(LEAGUE_API_ID)).thenReturn(Optional.of(season));
    }

    private StandingSyncService standings() {
        return new StandingSyncService(properties(), seasonRepository, fixtureRepository, standingApiClient,
                standingWriter, Clock.systemUTC());
    }

    private PlayerStatisticsSyncService playerStatistics() {
        return new PlayerStatisticsSyncService(properties(), seasonRepository,
                playerStatisticsApiClient, playerStatisticsWriter, playerStatisticRepository, seasonProgress);
    }

    @Test
    void standingsAreNotRequestedForACompetitionTheProviderDoesNotCover() {
        givenSeason(season(false, true));

        standings().syncStandings();

        verify(standingApiClient, never()).standingsByLeagueSeason(anyLong(), anyInt());
    }

    @Test
    void standingsAreStillRequestedWhenTheProviderCoversThem() {
        givenSeason(season(true, true));
        when(standingApiClient.standingsByLeagueSeason(LEAGUE_API_ID, 2026)).thenReturn(List.of());

        standings().syncStandings();

        verify(standingApiClient).standingsByLeagueSeason(LEAGUE_API_ID, 2026);
    }

    @Test
    void aTableIsNotAskedForAgainUntilAMatchCouldHaveMovedIt() {
        Season season = season(true, true);
        givenSeason(season);
        when(standingApiClient.standingsByLeagueSeason(LEAGUE_API_ID, 2026)).thenReturn(List.of());
        StandingSyncService service = standings();

        service.syncStandings();
        when(fixtureRepository.hasMatchMovingTheTable(any(), any())).thenReturn(false);
        service.syncStandings();
        when(fixtureRepository.hasMatchMovingTheTable(any(), any())).thenReturn(true);
        service.syncStandings();

        verify(standingApiClient, times(2)).standingsByLeagueSeason(LEAGUE_API_ID, 2026);
    }

    @Test
    void playerStatisticsAreNotPagedThroughForACompetitionTheProviderDoesNotCover() {
        givenSeason(season(true, false));

        playerStatistics().syncPlayerStatistics();

        verify(playerStatisticsApiClient, never()).playersByLeagueSeason(anyLong(), anyInt());
    }

    @Test
    void playerStatisticsAreStillRequestedWhenTheProviderCoversThem() {
        givenSeason(season(true, true));
        when(playerStatisticsApiClient.playersByLeagueSeason(LEAGUE_API_ID, 2026)).thenReturn(List.of());

        playerStatistics().syncPlayerStatistics();

        verify(playerStatisticsApiClient).playersByLeagueSeason(LEAGUE_API_ID, 2026);
    }

    @Test
    void playerStatisticsOfAFinishedSeasonWeAlreadyHaveAreNotPagedThroughAgain() {
        Season season = season(true, true);
        givenSeason(season);
        when(seasonProgress.concluded(season)).thenReturn(true);
        when(playerStatisticRepository.existsBySeason(season)).thenReturn(true);

        playerStatistics().syncPlayerStatistics();

        verify(playerStatisticsApiClient, never()).playersByLeagueSeason(anyLong(), anyInt());
    }

    @Test
    void playerStatisticsOfAFinishedSeasonWeNeverStoredAreStillFetchedOnce() {
        Season season = season(true, true);
        givenSeason(season);
        when(seasonProgress.concluded(season)).thenReturn(true);
        when(playerStatisticRepository.existsBySeason(season)).thenReturn(false);
        when(playerStatisticsApiClient.playersByLeagueSeason(LEAGUE_API_ID, 2026)).thenReturn(List.of());

        playerStatistics().syncPlayerStatistics();

        verify(playerStatisticsApiClient).playersByLeagueSeason(LEAGUE_API_ID, 2026);
    }
}
