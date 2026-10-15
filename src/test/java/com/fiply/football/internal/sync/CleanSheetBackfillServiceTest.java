package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.config.ApiFootballQuota;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.client.dto.fixture.LineupDto;
import com.fiply.football.internal.domain.CleanSheetBacklogEntry;
import com.fiply.football.internal.domain.CleanSheetBacklogRepository;
import com.fiply.football.internal.gateway.FixtureApiClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Limit;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CleanSheetBackfillServiceTest {

    @Mock
    CleanSheetBacklogRepository backlogRepository;

    @Mock
    FixtureApiClient fixtureApiClient;

    @Mock
    CleanSheetBackfillWriter writer;

    @Mock
    ApiFootballQuota quota;

    private CleanSheetBackfillService service() {
        CleanSheetBackfillService service = new CleanSheetBackfillService(
                new FootballSyncProperties(true, List.of(), null, null, null, null),
                backlogRepository, fixtureApiClient, writer, quota);
        ReflectionTestUtils.setField(service, "batch", 300);
        ReflectionTestUtils.setField(service, "reserve", 5000);
        return service;
    }

    private void remaining(int dayRemaining) {
        when(quota.latest()).thenReturn(Optional.of(
                new ApiFootballQuota.Snapshot(dayRemaining, 7500, 290, 300, Instant.now())));
    }

    @Test
    void theBatchShrinksToWhatTheDayCanSpareAboveTheReserve() {
        remaining(5003);
        when(backlogRepository.findByCountedAtIsNullOrderById(any())).thenReturn(List.of());

        service().countPreviousSeasonCleanSheets();

        verify(backlogRepository).findByCountedAtIsNullOrderById(Limit.of(60));
    }

    @Test
    void aDayAlreadyBelowTheReserveFetchesNothing() {
        remaining(90);

        service().countPreviousSeasonCleanSheets();

        verify(backlogRepository, never()).findByCountedAtIsNullOrderById(any());
        verify(fixtureApiClient, never()).fixturesKeyedById(anyCollection());
    }

    @Test
    void oneRequestCountsSeveralMatchesAndAMatchMissingFromTheAnswerCountsAsNoLineups() {
        remaining(7000);
        CleanSheetBacklogEntry first = entry(11L, 9001L);
        CleanSheetBacklogEntry second = entry(12L, 9002L);
        when(backlogRepository.findByCountedAtIsNullOrderById(any())).thenReturn(List.of(first, second));
        List<LineupDto> lineups = List.of(mock(LineupDto.class));
        when(fixtureApiClient.fixturesKeyedById(List.of(9001L, 9002L))).thenReturn(Map.of(9001L,
                new FixtureDto(new FixtureDto.Fixture(9001L, null, null), null, null, null, null, List.of(),
                        lineups, List.of())));

        service().countPreviousSeasonCleanSheets();

        verify(writer).count(11L, lineups);
        verify(writer).count(12L, List.of());
    }

    @Test
    void aMatchAnsweredWithoutItsLineupsBlockIsNeitherCountedNorFailed() {
        remaining(7000);
        CleanSheetBacklogEntry entry = mock(CleanSheetBacklogEntry.class);
        when(entry.getFixtureApiId()).thenReturn(9001L);
        when(backlogRepository.findByCountedAtIsNullOrderById(any())).thenReturn(List.of(entry));
        when(fixtureApiClient.fixturesKeyedById(List.of(9001L))).thenReturn(Map.of(9001L,
                new FixtureDto(new FixtureDto.Fixture(9001L, null, null), null, null, null, null, List.of(),
                        null, List.of())));

        service().countPreviousSeasonCleanSheets();

        verify(writer, never()).count(anyLong(), any());
        verify(writer, never()).failed(anyLong(), any());
    }

    private static CleanSheetBacklogEntry entry(long id, long fixtureApiId) {
        CleanSheetBacklogEntry entry = mock(CleanSheetBacklogEntry.class);
        when(entry.getId()).thenReturn(id);
        when(entry.getFixtureApiId()).thenReturn(fixtureApiId);
        return entry;
    }
}
