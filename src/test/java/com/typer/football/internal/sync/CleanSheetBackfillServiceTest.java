package com.typer.football.internal.sync;

import com.typer.football.internal.client.config.ApiFootballQuota;
import com.typer.football.internal.domain.CleanSheetBacklogRepository;
import com.typer.football.internal.gateway.LineupApiClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Limit;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CleanSheetBackfillServiceTest {

    @Mock
    CleanSheetBacklogRepository backlogRepository;

    @Mock
    LineupApiClient lineupApiClient;

    @Mock
    CleanSheetBackfillWriter writer;

    @Mock
    ApiFootballQuota quota;

    private CleanSheetBackfillService service() {
        CleanSheetBackfillService service = new CleanSheetBackfillService(
                new FootballSyncProperties(true, List.of(), null, null, null, null),
                backlogRepository, lineupApiClient, writer, quota);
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
        remaining(5120);
        when(backlogRepository.findByCountedAtIsNullOrderById(any())).thenReturn(List.of());

        service().countPreviousSeasonCleanSheets();

        verify(backlogRepository).findByCountedAtIsNullOrderById(Limit.of(120));
    }

    @Test
    void aDayAlreadyBelowTheReserveFetchesNothing() {
        remaining(90);

        service().countPreviousSeasonCleanSheets();

        verify(backlogRepository, never()).findByCountedAtIsNullOrderById(any());
        verify(lineupApiClient, never()).lineupsByFixture(anyLong());
    }
}
