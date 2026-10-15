package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.config.ApiFootballQuota;
import com.fiply.football.internal.client.dto.fixture.FixtureStatisticsDto;
import com.fiply.football.internal.client.dto.fixture.LineupDto;
import com.fiply.football.internal.client.exception.ApiFootballException;
import com.fiply.football.internal.client.exception.ApiFootballRateLimitException;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.MissingFixtureDetails;
import com.fiply.football.internal.gateway.FixtureStatisticsApiClient;
import com.fiply.football.internal.gateway.LineupApiClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Limit;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MatchDetailsBackfillServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-15T10:00:00Z");
    private static final OffsetDateTime NOW_UTC = OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC);

    @Mock
    FixtureRepository fixtureRepository;

    @Mock
    FixtureStatisticsApiClient statisticsApiClient;

    @Mock
    FixtureStatisticsSyncWriter statisticsWriter;

    @Mock
    LineupApiClient lineupApiClient;

    @Mock
    LineupSyncWriter lineupWriter;

    @Mock
    ApiFootballQuota quota;

    private MatchDetailsBackfillService service() {
        MatchDetailsBackfillService service = new MatchDetailsBackfillService(
                new FootballSyncProperties(true, List.of(), null, null, null, null),
                fixtureRepository, statisticsApiClient, statisticsWriter, lineupApiClient, lineupWriter, quota,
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

    @Test
    void bothMissingPartsAreFetchedAndTheMatchIsMarked() {
        remaining(7000);
        pending(new MissingFixtureDetails(1L, true, true));
        List<FixtureStatisticsDto> statistics = List.of(mock(FixtureStatisticsDto.class));
        List<LineupDto> lineups = List.of(mock(LineupDto.class));
        when(statisticsApiClient.statisticsByFixture(1L)).thenReturn(statistics);
        when(lineupApiClient.lineupsByFixture(1L)).thenReturn(lineups);

        service().backfillMatchDetails();

        verify(fixtureRepository).findFinishedMissingDetails(
                FixtureStatus.FINISHED, OffsetDateTime.parse("2026-10-13T10:00:00Z"), Limit.of(300));
        verify(statisticsWriter).upsertStatistics(1L, statistics);
        verify(lineupWriter).upsertLineups(1L, lineups);
        verify(fixtureRepository).markDetailsBackfilled(1L, NOW_UTC);
    }

    @Test
    void onlyTheMissingPartIsAskedFor() {
        remaining(7000);
        pending(new MissingFixtureDetails(1L, true, false));
        when(statisticsApiClient.statisticsByFixture(1L)).thenReturn(List.of());

        service().backfillMatchDetails();

        verify(lineupApiClient, never()).lineupsByFixture(anyLong());
        verify(statisticsWriter, never()).upsertStatistics(anyLong(), any());
    }

    @Test
    void anEmptyAnswerStillMarksTheMatchSoItIsNotAskedForAgain() {
        remaining(7000);
        pending(new MissingFixtureDetails(1L, true, true));
        when(statisticsApiClient.statisticsByFixture(1L)).thenReturn(List.of());
        when(lineupApiClient.lineupsByFixture(1L)).thenReturn(List.of());

        service().backfillMatchDetails();

        verify(fixtureRepository).markDetailsBackfilled(1L, NOW_UTC);
    }

    @Test
    void theBatchCountsTwoRequestsPerMatchAboveTheReserve() {
        remaining(5120);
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
    void aFailedMatchStaysUnmarkedAndABackoffStopsTheRun() {
        remaining(7000);
        pending(new MissingFixtureDetails(1L, true, false),
                new MissingFixtureDetails(2L, true, false),
                new MissingFixtureDetails(3L, true, false));
        when(statisticsApiClient.statisticsByFixture(1L)).thenThrow(new ApiFootballException("boom"));
        when(statisticsApiClient.statisticsByFixture(2L)).thenThrow(new ApiFootballRateLimitException("daily limit"));

        service().backfillMatchDetails();

        verify(statisticsApiClient, never()).statisticsByFixture(3L);
        verify(fixtureRepository, never()).markDetailsBackfilled(anyLong(), any());
    }
}
