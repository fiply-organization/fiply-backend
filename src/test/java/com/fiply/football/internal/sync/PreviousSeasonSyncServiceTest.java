package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.client.dto.player.PlayerStatisticsDto;
import com.fiply.football.internal.client.dto.standing.StandingsResponseDto;
import com.fiply.football.internal.domain.FixtureLineupRepository;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonRepository;
import com.fiply.football.internal.gateway.FixtureApiClient;
import com.fiply.football.internal.gateway.PlayerStatisticsApiClient;
import com.fiply.football.internal.gateway.StandingApiClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PreviousSeasonSyncServiceTest {

    private static final long PREMIER_LEAGUE = 39L;

    @Mock
    SeasonRepository seasonRepository;

    @Mock
    FixtureLineupRepository lineupRepository;

    @Mock
    FixtureRepository fixtureRepository;

    @Mock
    StandingApiClient standingApiClient;

    @Mock
    PlayerStatisticsApiClient playerStatisticsApiClient;

    @Mock
    FixtureApiClient fixtureApiClient;

    @Mock
    StandingSyncWriter standingWriter;

    @Mock
    PlayerStatisticsSyncWriter playerWriter;

    @Mock
    PreviousSeasonWriter previousSeasonWriter;

    @Mock
    FixtureSyncWriter fixtureWriter;

    private PreviousSeasonSyncService service;
    private Season previous;

    @BeforeEach
    void setUp() {
        service = new PreviousSeasonSyncService(
                new FootballSyncProperties(true, List.of(PREMIER_LEAGUE), null, null, null, null),
                seasonRepository, lineupRepository, fixtureRepository,
                standingApiClient, playerStatisticsApiClient, fixtureApiClient, standingWriter, playerWriter,
                previousSeasonWriter, fixtureWriter);
        League league = League.fromApi(PREMIER_LEAGUE, "Premier League", "League", null, "England", "GB", null);
        Season current = Season.fromApi(league, 2026, LocalDate.parse("2026-08-15"), LocalDate.parse("2027-05-23"), true);
        previous = Season.fromApi(league, 2025, LocalDate.parse("2025-08-15"), LocalDate.parse("2026-05-24"), false);
        ReflectionTestUtils.setField(previous, "id", 7L);
        when(seasonRepository.findByLeague_ApiIdAndCurrentTrue(PREMIER_LEAGUE)).thenReturn(Optional.of(current));
        when(seasonRepository.findFirstByLeague_ApiIdAndYearLessThanOrderByYearDesc(PREMIER_LEAGUE, 2026))
                .thenReturn(Optional.of(previous));
    }

    @Test
    void aSeasonWithItsHistoryButNoMatchesGetsOnlyItsMatchesRecorded() {
        previous.markHistorySynced(OffsetDateTime.parse("2026-10-12T04:40:00Z"));
        when(fixtureRepository.existsBySeason(previous)).thenReturn(false);
        List<FixtureDto> fixtures = List.of(mock(FixtureDto.class), mock(FixtureDto.class));
        when(fixtureApiClient.fixturesByLeagueSeason(PREMIER_LEAGUE, 2025)).thenReturn(fixtures);
        when(fixtureWriter.recordPastFixture(any())).thenReturn(true);

        service.syncPreviousSeasons();

        verify(fixtureWriter, times(2)).recordPastFixture(any());
        verifyNoInteractions(standingApiClient, playerStatisticsApiClient, previousSeasonWriter);
    }

    @Test
    void aSeasonWithoutItsHistoryRecordsItsMatchesBeforeItsTableAndPlayers() {
        List<FixtureDto> fixtures = List.of(mock(FixtureDto.class));
        List<StandingsResponseDto.Standing> table = List.of(mock(StandingsResponseDto.Standing.class));
        List<PlayerStatisticsDto> players = List.of(mock(PlayerStatisticsDto.class));
        when(fixtureApiClient.fixturesByLeagueSeason(PREMIER_LEAGUE, 2025)).thenReturn(fixtures);
        when(fixtureWriter.recordPastFixture(any())).thenReturn(true);
        when(standingApiClient.standingsByLeagueSeason(PREMIER_LEAGUE, 2025)).thenReturn(table);
        when(playerStatisticsApiClient.playersByLeagueSeason(PREMIER_LEAGUE, 2025)).thenReturn(players);

        service.syncPreviousSeasons();

        InOrder order = inOrder(fixtureWriter, standingWriter, playerWriter, previousSeasonWriter);
        order.verify(fixtureWriter).recordPastFixture(any());
        order.verify(standingWriter).upsertStandings(previous, table);
        order.verify(playerWriter).upsertPlayerStatistics(PREMIER_LEAGUE, previous, players);
        order.verify(previousSeasonWriter).completeHistory(eq(7L), any(), any(), eq(previous.isCoversLineups()));
    }

    @Test
    void aSeasonWithoutMatchesFromTheProviderFetchesNoTableYet() {
        when(fixtureApiClient.fixturesByLeagueSeason(PREMIER_LEAGUE, 2025)).thenReturn(List.of());

        service.syncPreviousSeasons();

        verifyNoInteractions(standingApiClient, playerStatisticsApiClient, previousSeasonWriter);
    }

    @Test
    void aSeasonWithItsHistoryAndItsMatchesCostsNothing() {
        previous.markHistorySynced(OffsetDateTime.parse("2026-10-12T04:40:00Z"));
        when(fixtureRepository.existsBySeason(previous)).thenReturn(true);

        service.syncPreviousSeasons();

        verify(fixtureApiClient, never()).fixturesByLeagueSeason(anyLong(), anyInt());
        verify(fixtureWriter, never()).recordPastFixture(any());
    }
}
