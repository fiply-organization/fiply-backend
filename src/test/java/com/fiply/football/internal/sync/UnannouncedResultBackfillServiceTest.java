package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.config.ApiFootballQuota;
import com.fiply.football.internal.client.dto.common.GoalsDto;
import com.fiply.football.internal.client.dto.common.LeagueRef;
import com.fiply.football.internal.client.dto.common.ScoreDto;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.client.exception.ApiFootballException;
import com.fiply.football.internal.client.exception.ApiFootballRateLimitException;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.gateway.FixtureApiClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Limit;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UnannouncedResultBackfillServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-15T10:00:00Z");
    private static final OffsetDateTime KICKOFF = OffsetDateTime.parse("2026-10-10T19:00:00+00:00");

    @Mock
    FixtureRepository fixtureRepository;

    @Mock
    FixtureApiClient fixtureApiClient;

    @Mock
    FixtureSyncWriter writer;

    @Mock
    ApiFootballQuota quota;

    private UnannouncedResultBackfillService service() {
        UnannouncedResultBackfillService service = new UnannouncedResultBackfillService(
                new FootballSyncProperties(true, List.of(), null, null, null, null),
                fixtureRepository, fixtureApiClient, writer, quota, Clock.fixed(NOW, ZoneOffset.UTC));
        ReflectionTestUtils.setField(service, "batch", 300);
        ReflectionTestUtils.setField(service, "reserve", 5000);
        return service;
    }

    private void remaining(int dayRemaining) {
        when(quota.latest()).thenReturn(Optional.of(
                new ApiFootballQuota.Snapshot(dayRemaining, 7500, 290, 300, Instant.now())));
    }

    private static Fixture fixture(long apiId) {
        League league = League.fromApi(1001L, "Mock League", "League", null, "Mockland", "MK", null);
        Season season = Season.fromApi(league, 2026, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31"), true);
        return Fixture.fromApi(apiId, season,
                Team.fromApi(2001L, "Home", "HOM", null, null),
                Team.fromApi(2002L, "Away", "AWY", null, null),
                KICKOFF, "Regular Season - 8");
    }

    private static FixtureDto dto(long apiId, String shortStatus) {
        return new FixtureDto(
                new FixtureDto.Fixture(apiId, KICKOFF, new FixtureDto.Status(shortStatus, null, null)),
                new LeagueRef(1001L, "Mock League", "Mockland", null, null, 2026, null),
                new FixtureDto.Teams(
                        new FixtureDto.Team(2001L, "Home", null, true),
                        new FixtureDto.Team(2002L, "Away", null, false)),
                new GoalsDto(1, 0),
                new ScoreDto(new GoalsDto(1, 0), null));
    }

    @Test
    void aMatchFinishedBeforeTheWindowGetsItsEventsAndIsAnnouncedAtItsKickoff() {
        remaining(7000);
        when(fixtureRepository.findFinishedNeverAnnounced(eq(FixtureStatus.FINISHED), any(), any()))
                .thenReturn(List.of(fixture(1570411L)));
        FixtureDto finished = dto(1570411L, "FT");
        when(fixtureApiClient.fixturesByIds(List.of(1570411L))).thenReturn(List.of(finished));
        when(fixtureApiClient.eventsByFixture(1570411L)).thenReturn(List.of());

        service().backfillUnannouncedResults();

        verify(fixtureRepository).findFinishedNeverAnnounced(
                FixtureStatus.FINISHED, OffsetDateTime.parse("2026-10-13T10:00:00Z"), Limit.of(300));
        verify(writer).applyFinished(finished, List.of(), KICKOFF);
    }

    @Test
    void theBatchShrinksToWhatTheDayCanSpareAboveTheReserve() {
        remaining(5120);
        when(fixtureRepository.findFinishedNeverAnnounced(any(), any(), any())).thenReturn(List.of());

        service().backfillUnannouncedResults();

        verify(fixtureRepository).findFinishedNeverAnnounced(any(), any(), eq(Limit.of(120)));
    }

    @Test
    void aDayAlreadyBelowTheReserveFetchesNothing() {
        remaining(90);

        service().backfillUnannouncedResults();

        verify(fixtureRepository, never()).findFinishedNeverAnnounced(any(), any(), any());
        verify(fixtureApiClient, never()).fixturesByIds(any());
    }

    @Test
    void fixturesAreAskedForTwentyAtATime() {
        remaining(7000);
        List<Fixture> pending = LongStream.rangeClosed(1, 25).mapToObj(UnannouncedResultBackfillServiceTest::fixture).toList();
        when(fixtureRepository.findFinishedNeverAnnounced(any(), any(), any())).thenReturn(pending);
        when(fixtureApiClient.fixturesByIds(any())).thenReturn(List.of());

        service().backfillUnannouncedResults();

        verify(fixtureApiClient).fixturesByIds(LongStream.rangeClosed(1, 20).boxed().toList());
        verify(fixtureApiClient).fixturesByIds(LongStream.rangeClosed(21, 25).boxed().toList());
        verify(fixtureApiClient, never()).eventsByFixture(anyLong());
    }

    @Test
    void aMatchNoLongerFinishedUpstreamLeavesTheBacklogWithoutBeingAnnounced() {
        remaining(7000);
        when(fixtureRepository.findFinishedNeverAnnounced(any(), any(), any()))
                .thenReturn(List.of(fixture(1L), fixture(2L)));
        FixtureDto cancelled = dto(1L, "CANC");
        FixtureDto postponed = dto(2L, "PST");
        when(fixtureApiClient.fixturesByIds(List.of(1L, 2L))).thenReturn(List.of(cancelled, postponed));

        service().backfillUnannouncedResults();

        verify(writer).applyCancelled(cancelled);
        verify(writer).upsertSchedule(postponed);
        verify(writer, never()).applyFinished(any(), any(), any());
        verify(fixtureApiClient, never()).eventsByFixture(anyLong());
    }

    @Test
    void oneFailingMatchDoesNotStopTheOthersButABackoffDoes() {
        remaining(7000);
        when(fixtureRepository.findFinishedNeverAnnounced(any(), any(), any()))
                .thenReturn(List.of(fixture(1L), fixture(2L), fixture(3L)));
        when(fixtureApiClient.fixturesByIds(List.of(1L, 2L, 3L)))
                .thenReturn(List.of(dto(1L, "FT"), dto(2L, "FT"), dto(3L, "FT")));
        when(fixtureApiClient.eventsByFixture(1L)).thenThrow(new ApiFootballException("boom"));
        when(fixtureApiClient.eventsByFixture(2L)).thenThrow(new ApiFootballRateLimitException("daily limit"));

        service().backfillUnannouncedResults();

        verify(fixtureApiClient, times(2)).eventsByFixture(anyLong());
        verify(writer, never()).applyFinished(any(), any(), any());
    }
}
