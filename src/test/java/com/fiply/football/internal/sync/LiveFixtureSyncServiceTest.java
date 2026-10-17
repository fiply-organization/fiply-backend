package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.dto.common.GoalsDto;
import com.fiply.football.internal.client.dto.common.LeagueRef;
import com.fiply.football.internal.client.dto.common.ScoreDto;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.client.dto.fixture.FixtureStatisticsDto;
import com.fiply.football.internal.client.dto.fixture.LineupDto;
import com.fiply.football.internal.client.exception.ApiFootballRateLimitException;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureLineupRepository;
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
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LiveFixtureSyncServiceTest {

    @Mock
    FootballSyncProperties properties;

    @Mock
    FixtureApiClient fixtureApiClient;

    @Mock
    FixtureRepository fixtureRepository;

    @Mock
    FixtureSyncWriter writer;

    @Mock
    FixtureLineupRepository lineupRepository;

    @Mock
    LineupSyncWriter lineupWriter;

    @Mock
    FixtureStatisticsSyncWriter statisticsWriter;

    private LiveFixtureSyncService service() {
        return new LiveFixtureSyncService(properties, fixtureApiClient, fixtureRepository, writer,
                lineupRepository, lineupWriter, statisticsWriter, Clock.systemUTC());
    }

    private static Fixture fixture(long apiId) {
        League league = League.fromApi(1001L, "Mock League", "League", null, "Mockland", "MK", null);
        Season season = Season.fromApi(league, 2026, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31"), true);
        return Fixture.fromApi(apiId, season,
                Team.fromApi(2001L, "Home", "HOM", null, null),
                Team.fromApi(2002L, "Away", "AWY", null, null),
                OffsetDateTime.parse("2026-07-05T14:00:00+00:00"), "Regular Season - 5");
    }

    private static FixtureDto liveDto(long apiId) {
        return new FixtureDto(
                new FixtureDto.Fixture(apiId,
                        OffsetDateTime.parse("2026-07-05T14:00:00+00:00"),
                        new FixtureDto.Status("2H", 60, null)),
                new LeagueRef(1001L, "Mock League", "Mockland", null, null, 2026, null),
                new FixtureDto.Teams(
                        new FixtureDto.Team(2001L, "Home", null, true),
                        new FixtureDto.Team(2002L, "Away", null, false)),
                new GoalsDto(1, 0),
                new ScoreDto(null, null)
        );
    }

    @Test
    void syncLiveFixtures_concurrentUpdate_skipsThatFixtureAndKeepsGoing() {
        when(properties.isEnabled()).thenReturn(true);
        when(properties.livePollWindow()).thenReturn(Duration.ofHours(6));
        when(fixtureRepository.findLivePollCandidates(any(FixtureStatus.class), any(FixtureStatus.class), any(), any()))
                .thenReturn(List.of(fixture(9001L), fixture(9002L)));
        when(fixtureApiClient.fixturesByIds(anyCollection()))
                .thenReturn(List.of(liveDto(9001L), liveDto(9002L)));
        doThrow(new ObjectOptimisticLockingFailureException(Fixture.class, 9001L))
                .when(writer).upsertFixture(liveDto(9001L));

        service().syncLiveFixtures();

        verify(writer).upsertFixture(liveDto(9001L));
        verify(writer).upsertFixture(liveDto(9002L));
    }

    @Test
    void syncLiveFixtures_rateLimited_stopsWithoutTouchingTheWriter() {
        when(properties.isEnabled()).thenReturn(true);
        when(properties.livePollWindow()).thenReturn(Duration.ofHours(6));
        when(fixtureRepository.findLivePollCandidates(any(FixtureStatus.class), any(FixtureStatus.class), any(), any()))
                .thenReturn(List.of(fixture(9001L)));
        when(fixtureApiClient.fixturesByIds(anyCollection()))
                .thenThrow(new ApiFootballRateLimitException("rate limit"));

        service().syncLiveFixtures();

        verify(writer, never()).upsertFixture(any());
    }

    private static FixtureDto finishedDto(long apiId) {
        return new FixtureDto(
                new FixtureDto.Fixture(apiId,
                        OffsetDateTime.parse("2026-07-05T14:00:00+00:00"),
                        new FixtureDto.Status("FT", 90, null)),
                new LeagueRef(1001L, "Mock League", "Mockland", null, null, 2026, null),
                new FixtureDto.Teams(
                        new FixtureDto.Team(2001L, "Home", null, true),
                        new FixtureDto.Team(2002L, "Away", null, false)),
                new GoalsDto(2, 1),
                new ScoreDto(null, null)
        );
    }

    @Test
    void sweepStaleFixtures_settlesAMatchTheLivePollWindowHasAlreadyAbandoned() {
        when(properties.isEnabled()).thenReturn(true);
        when(properties.livePollWindow()).thenReturn(Duration.ofHours(6));
        when(fixtureRepository.findStaleUnsettled(eq(FixtureStatus.LIVE), eq(FixtureStatus.UPCOMING),
                any(), any(Limit.class)))
                .thenReturn(List.of(fixture(9001L)));
        when(fixtureApiClient.fixturesByIds(anyCollection())).thenReturn(List.of(finishedDto(9001L)));
        when(fixtureApiClient.eventsByFixture(9001L)).thenReturn(List.of());

        service().sweepStaleFixtures();

        verify(writer).applyFinished(eq(finishedDto(9001L)), eq(List.of()), any(OffsetDateTime.class));
    }

    @Test
    void sweepStaleFixtures_voidsAMatchAbandonedLongerThanTheGracePeriod() {
        when(properties.isEnabled()).thenReturn(true);
        when(properties.livePollWindow()).thenReturn(Duration.ofHours(6));
        when(fixtureRepository.findByStatusAndKickoffAtBefore(eq(FixtureStatus.ABANDONED), any()))
                .thenReturn(List.of(fixture(9001L)));
        when(fixtureRepository.findStaleUnsettled(any(), any(), any(), any(Limit.class))).thenReturn(List.of());

        service().sweepStaleFixtures();

        verify(writer).voidAbandoned(9001L);
    }

    @Test
    void sweepStaleFixtures_nothingStuck_spendsNoRequest() {
        when(properties.isEnabled()).thenReturn(true);
        when(properties.livePollWindow()).thenReturn(Duration.ofHours(6));
        when(fixtureRepository.findStaleUnsettled(any(), any(), any(), any(Limit.class)))
                .thenReturn(List.of());

        service().sweepStaleFixtures();

        verify(fixtureApiClient, never()).fixturesByIds(anyCollection());
    }

    private static FixtureDto withDetails(FixtureDto dto, List<LineupDto> lineups, List<FixtureStatisticsDto> statistics) {
        return new FixtureDto(dto.fixture(), dto.league(), dto.teams(), dto.goals(), dto.score(), List.of(),
                lineups, statistics);
    }

    private void polling(FixtureDto... answer) {
        when(properties.isEnabled()).thenReturn(true);
        when(properties.livePollWindow()).thenReturn(Duration.ofHours(6));
        when(fixtureRepository.findLivePollCandidates(any(FixtureStatus.class), any(FixtureStatus.class), any(), any()))
                .thenReturn(List.of(fixture(9001L)));
        when(fixtureApiClient.fixturesByIds(anyCollection())).thenReturn(List.of(answer));
    }

    @Test
    void syncLiveFixtures_storesTheStatisticsAndLineUpsTheSameAnswerCarries() {
        List<LineupDto> lineups = List.of(mock(LineupDto.class));
        List<FixtureStatisticsDto> statistics = List.of(mock(FixtureStatisticsDto.class));
        polling(withDetails(liveDto(9001L), lineups, statistics));

        service().syncLiveFixtures();

        verify(lineupWriter).upsertLineups(9001L, lineups);
        verify(statisticsWriter).upsertStatistics(9001L, statistics);
    }

    @Test
    void syncLiveFixtures_leavesAlreadyStoredLineUpsAloneButKeepsTheStatisticsCurrent() {
        List<FixtureStatisticsDto> statistics = List.of(mock(FixtureStatisticsDto.class));
        polling(withDetails(liveDto(9001L), List.of(mock(LineupDto.class)), statistics));
        when(lineupRepository.findSyncedFixtureApiIds(List.of(9001L))).thenReturn(List.of(9001L));

        service().syncLiveFixtures();

        verify(lineupWriter, never()).upsertLineups(anyLong(), any());
        verify(statisticsWriter).upsertStatistics(9001L, statistics);
    }

    @Test
    void syncLiveFixtures_fillsTheKitColoursAStoredLineUpWasSavedWithout() {
        List<LineupDto> lineups = List.of(mock(LineupDto.class));
        polling(withDetails(liveDto(9001L), lineups, List.of()));
        when(lineupRepository.findSyncedFixtureApiIds(List.of(9001L))).thenReturn(List.of(9001L));
        when(lineupRepository.findFixtureApiIdsWithoutKit(List.of(9001L))).thenReturn(List.of(9001L));

        service().syncLiveFixtures();

        verify(lineupWriter).recordKits(9001L, lineups);
        verify(lineupWriter, never()).upsertLineups(anyLong(), any());
    }

    @Test
    void syncLiveFixtures_leavesTheKitAloneOnceTheStoredLineUpHasIt() {
        polling(withDetails(liveDto(9001L), List.of(mock(LineupDto.class)), List.of()));
        when(lineupRepository.findSyncedFixtureApiIds(List.of(9001L))).thenReturn(List.of(9001L));

        service().syncLiveFixtures();

        verify(lineupWriter, never()).recordKits(anyLong(), any());
    }

    @Test
    void syncLiveFixtures_finalWhistleStillStoresTheLastStatistics() {
        List<FixtureStatisticsDto> statistics = List.of(mock(FixtureStatisticsDto.class));
        FixtureDto finished = withDetails(finishedDto(9001L), List.of(), statistics);
        polling(finished);
        when(fixtureApiClient.eventsByFixture(9001L)).thenReturn(List.of());

        service().syncLiveFixtures();

        verify(writer).applyFinished(eq(finished), eq(List.of()), any(OffsetDateTime.class));
        verify(statisticsWriter).upsertStatistics(9001L, statistics);
        verify(lineupWriter, never()).upsertLineups(anyLong(), any());
    }

    @Test
    void syncLiveFixtures_disabled_doesNothing() {
        when(properties.isEnabled()).thenReturn(false);

        service().syncLiveFixtures();

        verify(fixtureRepository, never()).findLivePollCandidates(any(), any(), any(), any());
    }
}
