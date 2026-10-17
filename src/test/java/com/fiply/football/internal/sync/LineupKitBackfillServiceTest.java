package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.config.ApiFootballQuota;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.client.dto.fixture.LineupDto;
import com.fiply.football.internal.client.exception.ApiFootballException;
import com.fiply.football.internal.client.exception.ApiFootballRateLimitException;
import com.fiply.football.internal.domain.FixtureRepository;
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
import java.util.stream.LongStream;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LineupKitBackfillServiceTest {

    @Mock
    FixtureRepository fixtureRepository;

    @Mock
    FixtureApiClient fixtureApiClient;

    @Mock
    LineupSyncWriter lineupWriter;

    @Mock
    ApiFootballQuota quota;

    private LineupKitBackfillService service() {
        LineupKitBackfillService service = new LineupKitBackfillService(
                new FootballSyncProperties(true, List.of(), null, null, null, null),
                fixtureRepository, fixtureApiClient, lineupWriter, quota);
        ReflectionTestUtils.setField(service, "batch", 600);
        ReflectionTestUtils.setField(service, "reserve", 5000);
        return service;
    }

    private void remaining(int dayRemaining) {
        when(quota.latest()).thenReturn(Optional.of(
                new ApiFootballQuota.Snapshot(dayRemaining, 7500, 290, 300, Instant.now())));
    }

    @Test
    void oneRequestCoversSeveralMatchesAndAMatchMissingFromTheAnswerIsStillRecorded() {
        remaining(7000);
        when(fixtureRepository.findWithUncheckedKits(FixtureStatus.FINISHED, Limit.of(600))).thenReturn(List.of(1L, 2L));
        List<LineupDto> lineups = List.of(mock(LineupDto.class));
        when(fixtureApiClient.fixturesKeyedById(List.of(1L, 2L))).thenReturn(Map.of(1L,
                new FixtureDto(new FixtureDto.Fixture(1L, null, null), null, null, null, null, List.of(),
                        lineups, List.of())));

        service().backfillKits();

        verify(fixtureApiClient, times(1)).fixturesKeyedById(anyCollection());
        verify(lineupWriter).recordKits(1L, lineups);
        verify(lineupWriter).recordKits(2L, List.of());
    }

    @Test
    void aMatchAnsweredWithoutItsLineupsBlockIsLeftForTheNextRun() {
        remaining(7000);
        when(fixtureRepository.findWithUncheckedKits(FixtureStatus.FINISHED, Limit.of(600))).thenReturn(List.of(1L));
        when(fixtureApiClient.fixturesKeyedById(List.of(1L))).thenReturn(Map.of(1L,
                new FixtureDto(new FixtureDto.Fixture(1L, null, null), null, null, null, null, List.of(),
                        null, List.of())));

        service().backfillKits();

        verify(lineupWriter, never()).recordKits(anyLong(), any());
    }

    @Test
    void theBatchShrinksToTwentyMatchesPerRequestAboveTheReserve() {
        remaining(5003);
        when(fixtureRepository.findWithUncheckedKits(any(), any())).thenReturn(List.of());

        service().backfillKits();

        verify(fixtureRepository).findWithUncheckedKits(FixtureStatus.FINISHED, Limit.of(60));
    }

    @Test
    void aDayAlreadyBelowTheReserveFetchesNothing() {
        remaining(90);

        service().backfillKits();

        verify(fixtureRepository, never()).findWithUncheckedKits(any(), any());
    }

    @Test
    void aFailedRequestRecordsNothingAndABackoffStopsTheRun() {
        remaining(7000);
        when(fixtureRepository.findWithUncheckedKits(any(), any()))
                .thenReturn(LongStream.rangeClosed(1, 41).boxed().toList());
        when(fixtureApiClient.fixturesKeyedById(anyCollection()))
                .thenThrow(new ApiFootballException("boom"))
                .thenThrow(new ApiFootballRateLimitException("daily limit"));

        service().backfillKits();

        verify(fixtureApiClient, times(2)).fixturesKeyedById(anyCollection());
        verify(lineupWriter, never()).recordKits(anyLong(), any());
    }
}
