package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.dto.common.GoalsDto;
import com.fiply.football.internal.client.dto.common.LeagueRef;
import com.fiply.football.internal.client.dto.common.ScoreDto;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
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
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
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

    private LiveFixtureSyncService service() {
        return new LiveFixtureSyncService(properties, fixtureApiClient, fixtureRepository, writer);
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
                new FixtureDto.Fixture(apiId, null, "UTC",
                        OffsetDateTime.parse("2026-07-05T14:00:00+00:00"), null, null, null,
                        new FixtureDto.Status("Second Half", "2H", 60, null)),
                new LeagueRef(1001L, "Mock League", "Mockland", null, null, 2026, null),
                new FixtureDto.Teams(
                        new FixtureDto.Team(2001L, "Home", null, true),
                        new FixtureDto.Team(2002L, "Away", null, false)),
                new GoalsDto(1, 0),
                new ScoreDto(null, null, null, null)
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
                new FixtureDto.Fixture(apiId, null, "UTC",
                        OffsetDateTime.parse("2026-07-05T14:00:00+00:00"), null, null, null,
                        new FixtureDto.Status("Match Finished", "FT", 90, null)),
                new LeagueRef(1001L, "Mock League", "Mockland", null, null, 2026, null),
                new FixtureDto.Teams(
                        new FixtureDto.Team(2001L, "Home", null, true),
                        new FixtureDto.Team(2002L, "Away", null, false)),
                new GoalsDto(2, 1),
                new ScoreDto(null, null, null, null)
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

    @Test
    void syncLiveFixtures_disabled_doesNothing() {
        when(properties.isEnabled()).thenReturn(false);

        service().syncLiveFixtures();

        verify(fixtureRepository, never()).findLivePollCandidates(any(), any(), any(), any());
    }
}
