package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.config.ApiFootballQuota;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.client.dto.fixture.FixtureEventDto;
import com.fiply.football.internal.client.dto.fixture.FixtureStatisticsDto;
import com.fiply.football.internal.client.dto.fixture.LineupDto;
import com.fiply.football.internal.client.exception.ApiFootballException;
import com.fiply.football.internal.client.exception.ApiFootballRateLimitException;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.MissingFixtureDetails;
import com.fiply.football.internal.gateway.FixtureApiClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.LongStream;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MatchDetailsBackfillServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-15T10:00:00Z");
    private static final OffsetDateTime NOW_UTC = OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC);

    @Mock
    FixtureRepository fixtureRepository;

    @Mock
    FixtureApiClient fixtureApiClient;

    @Mock
    FixtureStatisticsSyncWriter statisticsWriter;

    @Mock
    LineupSyncWriter lineupWriter;

    @Mock
    FixtureSyncWriter fixtureWriter;

    @Mock
    ApiFootballQuota quota;

    private MatchDetailsBackfillService service() {
        MatchDetailsBackfillService service = new MatchDetailsBackfillService(
                new FootballSyncProperties(true, List.of(), null, null, null, null),
                fixtureRepository, fixtureApiClient, statisticsWriter, lineupWriter, fixtureWriter, quota,
                Clock.fixed(NOW, ZoneOffset.UTC));
        ReflectionTestUtils.setField(service, "batch", 300);
        ReflectionTestUtils.setField(service, "reserve", 5000);
        return service;
    }

    private void remaining(int dayRemaining) {
        when(quota.latest()).thenReturn(Optional.of(
                new ApiFootballQuota.Snapshot(dayRemaining, 7500, 290, 300, Instant.now())));
    }

    private void pending(MissingFixtureDetails... missing) {
        when(fixtureRepository.findFinishedMissingDetails(eq(FixtureStatus.FINISHED), any(), any()))
                .thenReturn(List.of(missing));
    }

    private static FixtureDto withDetails(long apiId, List<LineupDto> lineups, List<FixtureStatisticsDto> statistics) {
        return new FixtureDto(new FixtureDto.Fixture(apiId, null, null), null, null, null, null, List.of(),
                lineups, statistics);
    }

    @Test
    void bothMissingPartsComeFromOneRequestAndTheMatchIsMarked() {
        remaining(7000);
        pending(new MissingFixtureDetails(1L, true, true));
        List<FixtureStatisticsDto> statistics = List.of(mock(FixtureStatisticsDto.class));
        List<LineupDto> lineups = List.of(mock(LineupDto.class));
        when(fixtureApiClient.fixturesKeyedById(List.of(1L))).thenReturn(Map.of(1L, withDetails(1L, lineups, statistics)));

        service().backfillMatchDetails();

        verify(fixtureRepository).findFinishedMissingDetails(
                FixtureStatus.FINISHED, OffsetDateTime.parse("2026-10-13T10:00:00Z"), Limit.of(300));
        verify(statisticsWriter).upsertStatistics(1L, statistics);
        verify(lineupWriter).upsertLineups(1L, lineups);
        verify(fixtureRepository).markDetailsBackfilled(1L, NOW_UTC);
    }

    @Test
    void theMatchEventsComeAlongInTheSameRequest() {
        remaining(7000);
        pending(new MissingFixtureDetails(1L, true, true));
        List<FixtureEventDto> events = List.of(mock(FixtureEventDto.class));
        when(fixtureApiClient.fixturesKeyedById(List.of(1L))).thenReturn(Map.of(1L, new FixtureDto(
                new FixtureDto.Fixture(1L, null, null), null, null, null, null, events, List.of(), List.of())));

        service().backfillMatchDetails();

        verify(fixtureWriter).fillMissingEvents(1L, events);
        verify(fixtureRepository).markDetailsBackfilled(1L, NOW_UTC);
    }

    @Test
    void onlyTheMissingPartIsWritten() {
        remaining(7000);
        pending(new MissingFixtureDetails(1L, true, false));
        List<FixtureStatisticsDto> statistics = List.of(mock(FixtureStatisticsDto.class));
        when(fixtureApiClient.fixturesKeyedById(List.of(1L)))
                .thenReturn(Map.of(1L, withDetails(1L, List.of(mock(LineupDto.class)), statistics)));

        service().backfillMatchDetails();

        verify(statisticsWriter).upsertStatistics(1L, statistics);
        verify(lineupWriter, never()).upsertLineups(anyLong(), any());
    }

    @Test
    void aMatchTheProviderSentNothingForIsStillMarkedSoItIsNotAskedForAgain() {
        remaining(7000);
        pending(new MissingFixtureDetails(1L, true, true), new MissingFixtureDetails(2L, true, true));
        when(fixtureApiClient.fixturesKeyedById(List.of(1L, 2L)))
                .thenReturn(Map.of(1L, withDetails(1L, List.of(), List.of())));

        service().backfillMatchDetails();

        verify(statisticsWriter, never()).upsertStatistics(anyLong(), any());
        verify(lineupWriter, never()).upsertLineups(anyLong(), any());
        verify(fixtureRepository).markDetailsBackfilled(1L, NOW_UTC);
        verify(fixtureRepository).markDetailsBackfilled(2L, NOW_UTC);
    }

    @Test
    void aMatchAnsweredWithoutTheBlockItNeedsIsLeftUnmarkedForTheNextRun() {
        remaining(7000);
        pending(new MissingFixtureDetails(1L, true, false), new MissingFixtureDetails(2L, false, true));
        when(fixtureApiClient.fixturesKeyedById(List.of(1L, 2L))).thenReturn(Map.of(
                1L, withDetails(1L, List.of(), null),
                2L, withDetails(2L, null, List.of())));

        service().backfillMatchDetails();

        verify(fixtureRepository, never()).markDetailsBackfilled(anyLong(), any());
    }

    @Test
    void aMatchThatCannotBeSavedIsLeftForTheNextRunWithoutStoppingTheOthers() {
        remaining(7000);
        pending(new MissingFixtureDetails(1L, false, true), new MissingFixtureDetails(2L, false, true));
        List<LineupDto> broken = List.of(mock(LineupDto.class));
        List<LineupDto> fine = List.of(mock(LineupDto.class));
        when(fixtureApiClient.fixturesKeyedById(List.of(1L, 2L))).thenReturn(Map.of(
                1L, withDetails(1L, broken, List.of()),
                2L, withDetails(2L, fine, List.of())));
        doThrow(new DataIntegrityViolationException("duplicate key")).when(lineupWriter).upsertLineups(1L, broken);

        service().backfillMatchDetails();

        verify(lineupWriter).upsertLineups(2L, fine);
        verify(fixtureRepository, never()).markDetailsBackfilled(eq(1L), any());
        verify(fixtureRepository).markDetailsBackfilled(2L, NOW_UTC);
    }

    @Test
    void aMatchWhoseDataBreaksTheWriterDoesNotStopTheOthers() {
        remaining(7000);
        pending(new MissingFixtureDetails(1L, false, true), new MissingFixtureDetails(2L, false, true));
        List<LineupDto> broken = List.of(mock(LineupDto.class));
        List<LineupDto> fine = List.of(mock(LineupDto.class));
        when(fixtureApiClient.fixturesKeyedById(List.of(1L, 2L))).thenReturn(Map.of(
                1L, withDetails(1L, broken, List.of()),
                2L, withDetails(2L, fine, List.of())));
        doThrow(new NullPointerException("team")).when(lineupWriter).upsertLineups(1L, broken);

        service().backfillMatchDetails();

        verify(lineupWriter).upsertLineups(2L, fine);
        verify(fixtureRepository, never()).markDetailsBackfilled(eq(1L), any());
        verify(fixtureRepository).markDetailsBackfilled(2L, NOW_UTC);
    }

    @Test
    void oneRequestAboveTheReserveCoversTwentyMatches() {
        remaining(5003);
        pending();

        service().backfillMatchDetails();

        verify(fixtureRepository).findFinishedMissingDetails(any(), any(), eq(Limit.of(60)));
    }

    @Test
    void aDayAlreadyBelowTheReserveFetchesNothing() {
        remaining(90);

        service().backfillMatchDetails();

        verify(fixtureRepository, never()).findFinishedMissingDetails(any(), any(), any());
    }

    @Test
    void aFailedRequestLeavesItsMatchesUnmarkedAndABackoffStopsTheRun() {
        remaining(7000);
        pending(LongStream.rangeClosed(1, 41)
                .mapToObj(apiId -> new MissingFixtureDetails(apiId, true, false))
                .toArray(MissingFixtureDetails[]::new));
        when(fixtureApiClient.fixturesKeyedById(anyCollection()))
                .thenThrow(new ApiFootballException("boom"))
                .thenThrow(new ApiFootballRateLimitException("daily limit"));

        service().backfillMatchDetails();

        verify(fixtureApiClient, times(2)).fixturesKeyedById(anyCollection());
        verify(fixtureRepository, never()).markDetailsBackfilled(anyLong(), any());
    }
}
