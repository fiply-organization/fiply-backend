package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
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
import com.fiply.football.internal.domain.SeasonRepository;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.gateway.FixtureApiClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FixtureWindowSyncServiceTest {

    private static final long LEAGUE = 1001L;
    private static final long OTHER_LEAGUE = 1002L;

    @Mock
    FootballSyncProperties properties;

    @Mock
    FixtureApiClient fixtureApiClient;

    @Mock
    SeasonRepository seasonRepository;

    @Mock
    FixtureRepository fixtureRepository;

    @Mock
    FixtureSyncWriter writer;

    @Mock
    SeasonProgress seasonProgress;

    private FixtureWindowSyncService service() {
        return new FixtureWindowSyncService(properties, fixtureApiClient, seasonRepository, fixtureRepository, writer,
                seasonProgress, Clock.systemUTC());
    }

    private static Season season() {
        League league = League.fromApi(LEAGUE, "Mock League", "League", null, "Mockland", "MK", null);
        return Season.fromApi(league, 2026, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31"), true);
    }

    private static Fixture fixture(long apiId) {
        return Fixture.fromApi(apiId, season(),
                Team.fromApi(2001L, "Home", "HOM", null, null),
                Team.fromApi(2002L, "Away", "AWY", null, null),
                OffsetDateTime.parse("2026-07-05T14:00:00+00:00"), "Regular Season - 5");
    }

    private static FixtureDto dto(long apiId, String shortStatus) {
        return new FixtureDto(
                new FixtureDto.Fixture(apiId,
                        OffsetDateTime.parse("2026-07-05T14:00:00+00:00"),
                        new FixtureDto.Status(shortStatus, null, null)),
                new LeagueRef(LEAGUE, "Mock League", "Mockland", null, null, 2026, null),
                new FixtureDto.Teams(
                        new FixtureDto.Team(2001L, "Home", null, true),
                        new FixtureDto.Team(2002L, "Away", null, false)),
                new GoalsDto(1, 0),
                new ScoreDto(new GoalsDto(1, 0), null));
    }

    private void enabledFor(Long... leagues) {
        when(properties.isEnabled()).thenReturn(true);
        when(properties.leagueApiIds()).thenReturn(List.of(leagues));
        lenient().when(properties.correctionWindow()).thenReturn(Duration.ofHours(2));
    }

    private void windowReturns(long leagueApiId, List<FixtureDto> fixtures) {
        when(seasonRepository.findByLeague_ApiIdAndCurrentTrue(leagueApiId)).thenReturn(Optional.of(season()));
        when(fixtureApiClient.fixturesByLeagueSeasonRange(eq(leagueApiId), anyInt(), any(), any()))
                .thenReturn(fixtures);
    }

    private void noCorrectionCandidates() {
        when(properties.correctionWindow()).thenReturn(Duration.ofHours(2));
        when(fixtureRepository.findByStatusAndFinishedAnnouncedAtAfter(eq(FixtureStatus.FINISHED), any()))
                .thenReturn(List.of());
    }

    @Test
    void syncIsSkippedEntirelyWhenTurnedOff() {
        when(properties.isEnabled()).thenReturn(false);

        service().syncWindow();

        verify(fixtureApiClient, never()).fixturesByLeagueSeasonRange(anyLong(), anyInt(), any(), any());
    }

    @Test
    void aLeagueWithoutACurrentSeasonIsSkippedWithoutCallingTheProvider() {
        enabledFor(LEAGUE);
        when(seasonRepository.findByLeague_ApiIdAndCurrentTrue(LEAGUE)).thenReturn(Optional.empty());
        noCorrectionCandidates();

        service().syncWindow();

        verify(fixtureApiClient, never()).fixturesByLeagueSeasonRange(anyLong(), anyInt(), any(), any());
    }

    @Test
    void aLeagueWhoseSeasonIsOverIsSkippedWithoutCallingTheProvider() {
        enabledFor(LEAGUE);
        Season over = season();
        when(seasonRepository.findByLeague_ApiIdAndCurrentTrue(LEAGUE)).thenReturn(Optional.of(over));
        when(seasonProgress.concluded(over)).thenReturn(true);
        noCorrectionCandidates();

        service().syncWindow();

        verify(fixtureApiClient, never()).fixturesByLeagueSeasonRange(anyLong(), anyInt(), any(), any());
    }

    @Test
    void hittingTheRateLimitStopsTheWholeRunRatherThanBurningTheRemainingBudget() {
        enabledFor(LEAGUE, OTHER_LEAGUE);
        when(seasonRepository.findByLeague_ApiIdAndCurrentTrue(LEAGUE)).thenReturn(Optional.of(season()));
        when(fixtureApiClient.fixturesByLeagueSeasonRange(eq(LEAGUE), anyInt(), any(), any()))
                .thenThrow(new ApiFootballRateLimitException("429"));

        service().syncWindow();

        verify(seasonRepository, never()).findByLeague_ApiIdAndCurrentTrue(OTHER_LEAGUE);
        verify(fixtureRepository, never()).findByStatusAndFinishedAnnouncedAtAfter(any(), any());
    }

    @Test
    void aMatchTheLivePollOwnsIsLeftToTheLivePoll() {
        enabledFor(LEAGUE);
        windowReturns(LEAGUE, List.of(dto(9001L, "1H"), dto(9002L, "NS")));
        when(fixtureRepository.findLivePolledAmong(anyCollection(), eq(FixtureStatus.LIVE), eq(FixtureStatus.UPCOMING),
                any(), any())).thenReturn(Set.of(9001L));
        noCorrectionCandidates();

        service().syncWindow();

        verify(writer, never()).upsertFixture(dto(9001L, "1H"));
        verify(writer).upsertFixture(dto(9002L, "NS"));
    }

    @Test
    void oneLeagueFailingDoesNotStopTheOthers() {
        enabledFor(LEAGUE, OTHER_LEAGUE);
        when(seasonRepository.findByLeague_ApiIdAndCurrentTrue(LEAGUE)).thenReturn(Optional.of(season()));
        when(fixtureApiClient.fixturesByLeagueSeasonRange(eq(LEAGUE), anyInt(), any(), any()))
                .thenThrow(new ApiFootballException("boom"));
        windowReturns(OTHER_LEAGUE, List.of(dto(9002L, "NS")));
        noCorrectionCandidates();

        service().syncWindow();

        verify(writer).upsertFixture(any());
    }

    @Test
    void aFinishedFixtureIsAnnouncedOnceAndItsEventsFetched() {
        enabledFor(LEAGUE);
        windowReturns(LEAGUE, List.of(dto(9001L, "FT")));
        when(fixtureRepository.findByApiId(9001L)).thenReturn(Optional.of(fixture(9001L)));
        when(fixtureApiClient.eventsByFixture(9001L)).thenReturn(List.of());
        noCorrectionCandidates();

        service().syncWindow();

        verify(writer).applyFinished(any(), anyList(), any());
    }

    @Test
    void aFixtureWhoseResultWasAlreadyAnnouncedIsLeftToTheCorrectionSweep() {
        enabledFor(LEAGUE);
        windowReturns(LEAGUE, List.of(dto(9001L, "FT")));
        Fixture announced = fixture(9001L);
        announced.announceFinished("signature", OffsetDateTime.parse("2026-07-05T16:00:00+00:00"));
        when(fixtureRepository.findByApiId(9001L)).thenReturn(Optional.of(announced));
        noCorrectionCandidates();

        service().syncWindow();

        verify(writer, never()).applyFinished(any(), anyList(), any());
        verify(writer, never()).upsertFixture(any());
    }

    @Test
    void aCorrectedResultDoesNotAlsoLookLikeAGoalScoredRightNow() {
        enabledFor(LEAGUE);
        windowReturns(LEAGUE, List.of(dto(9001L, "FT")));
        Fixture announced = fixture(9001L);
        announced.announceFinished("old-signature", OffsetDateTime.parse("2026-07-05T16:00:00+00:00"));
        when(fixtureRepository.findByApiId(9001L)).thenReturn(Optional.of(announced));
        when(fixtureRepository.findByStatusAndFinishedAnnouncedAtAfter(eq(FixtureStatus.FINISHED), any()))
                .thenReturn(List.of(announced));
        when(fixtureApiClient.eventsByFixture(9001L)).thenReturn(List.of());

        service().syncWindow();

        verify(writer, never())
                .upsertFixture(any());
        verify(writer).applyFinished(any(), anyList(), any());
    }

    @Test
    void aRateLimitWhileApplyingStopsTheRunInsteadOfBurningTheRestOfTheQuota() {
        enabledFor(LEAGUE);
        windowReturns(LEAGUE, List.of(dto(9001L, "FT"), dto(9002L, "FT")));
        when(fixtureRepository.findByApiId(anyLong())).thenReturn(Optional.empty());
        when(fixtureApiClient.eventsByFixture(anyLong()))
                .thenThrow(new ApiFootballRateLimitException("429"));

        service().syncWindow();

        verify(fixtureApiClient, times(1)).eventsByFixture(anyLong());
        verify(fixtureRepository, never())
                .findByStatusAndFinishedAnnouncedAtAfter(any(), any());
    }

    @Test
    void aCancelledFixtureTakesTheCancellationPath() {
        enabledFor(LEAGUE);
        windowReturns(LEAGUE, List.of(dto(9001L, "CANC")));
        noCorrectionCandidates();

        service().syncWindow();

        verify(writer).applyCancelled(any());
        verify(writer, never()).upsertFixture(any());
    }

    @Test
    void anAlreadyAnnouncedFixtureIsRevisitedByTheCorrectionSweep() {
        enabledFor(LEAGUE);
        windowReturns(LEAGUE, List.of(dto(9001L, "FT")));
        Fixture announced = fixture(9001L);
        announced.announceFinished("old-signature", OffsetDateTime.parse("2026-07-05T16:00:00+00:00"));
        when(fixtureRepository.findByApiId(9001L)).thenReturn(Optional.of(announced));
        when(properties.correctionWindow()).thenReturn(Duration.ofHours(2));
        when(fixtureRepository.findByStatusAndFinishedAnnouncedAtAfter(eq(FixtureStatus.FINISHED), any()))
                .thenReturn(List.of(announced));
        when(fixtureApiClient.eventsByFixture(9001L)).thenReturn(List.of());

        service().syncWindow();

        verify(writer).applyFinished(any(), anyList(), any());
    }

    private Fixture announcedWithTheReportedScore(long apiId, Duration ago) {
        Fixture fixture = fixture(apiId);
        fixture.updateFromApi(fixture.getKickoffAt(), fixture.getRound(), "FT", FixtureStatus.FINISHED, 90,
                1, 0, 1, 0, null, null, null);
        fixture.announceFinished("signature", OffsetDateTime.now().minus(ago));
        when(fixtureRepository.findByApiId(apiId)).thenReturn(Optional.of(fixture));
        when(properties.correctionWindow()).thenReturn(Duration.ofHours(2));
        when(fixtureRepository.findByStatusAndFinishedAnnouncedAtAfter(eq(FixtureStatus.FINISHED), any()))
                .thenReturn(List.of(fixture));
        return fixture;
    }

    @Test
    void anUnchangedResultIsNotAskedForItsEventsOnEverySweep() {
        enabledFor(LEAGUE);
        windowReturns(LEAGUE, List.of(dto(9001L, "FT")));
        announcedWithTheReportedScore(9001L, Duration.ofMinutes(10));

        service().syncWindow();

        verify(fixtureApiClient, never()).eventsByFixture(anyLong());
        verify(writer, never()).applyFinished(any(), anyList(), any());
    }

    @Test
    void everyFinishedMatchGetsOneLastLookHalfwayThroughTheCorrectionWindow() {
        enabledFor(LEAGUE);
        windowReturns(LEAGUE, List.of(dto(9001L, "FT")));
        announcedWithTheReportedScore(9001L, Duration.ofMinutes(65));
        when(fixtureApiClient.eventsByFixture(9001L)).thenReturn(List.of());

        service().syncWindow();

        verify(writer).applyFinished(any(), anyList(), any());
    }

    @Test
    void aScoreThatMovedAfterTheWhistleIsLookedAtStraightAway() {
        enabledFor(LEAGUE);
        windowReturns(LEAGUE, List.of(dto(9001L, "FT")));
        Fixture fixture = announcedWithTheReportedScore(9001L, Duration.ofMinutes(10));
        fixture.updateFromApi(fixture.getKickoffAt(), fixture.getRound(), "FT", FixtureStatus.FINISHED, 90,
                0, 0, 0, 0, null, null, null);
        when(fixtureApiClient.eventsByFixture(9001L)).thenReturn(List.of());

        service().syncWindow();

        verify(writer).applyFinished(any(), anyList(), any());
    }

    @Test
    void aFixtureJustAnnouncedInThisRunIsNotReprocessedBySweep() {
        enabledFor(LEAGUE);
        windowReturns(LEAGUE, List.of(dto(9001L, "FT")));
        Fixture fresh = fixture(9001L);
        when(fixtureRepository.findByApiId(9001L)).thenReturn(Optional.of(fresh));
        when(fixtureApiClient.eventsByFixture(9001L)).thenReturn(List.of());
        when(properties.correctionWindow()).thenReturn(Duration.ofHours(2));
        when(fixtureRepository.findByStatusAndFinishedAnnouncedAtAfter(eq(FixtureStatus.FINISHED), any()))
                .thenReturn(List.of(fresh));

        service().syncWindow();

        verify(writer, org.mockito.Mockito.times(1)).applyFinished(any(), anyList(), any());
    }

    @Test
    void aConcurrentUpdateSkipsThatFixtureAndKeepsGoing() {
        enabledFor(LEAGUE);
        windowReturns(LEAGUE, List.of(dto(9001L, "NS")));
        doThrow(new ObjectOptimisticLockingFailureException(Fixture.class, 9001L))
                .when(writer).upsertFixture(any());
        noCorrectionCandidates();

        service().syncWindow();

        verify(writer).upsertFixture(any());
    }

    @Test
    void aLeagueWithNothingOnIsAskedOncePerHourRatherThanEveryRun() {
        enabledFor(LEAGUE);
        windowReturns(LEAGUE, List.of());
        noCorrectionCandidates();
        FixtureWindowSyncService service = service();

        service.syncWindow();
        service.syncWindow();

        verify(fixtureApiClient, times(1)).fixturesByLeagueSeasonRange(eq(LEAGUE), anyInt(), any(), any());
    }

    @Test
    void aLeagueWithAMatchAroundIsAskedOnEveryRun() {
        enabledFor(LEAGUE, OTHER_LEAGUE);
        when(fixtureRepository.findLeaguesInPlayAround(any(), any(), any(), any())).thenReturn(Set.of(LEAGUE));
        windowReturns(LEAGUE, List.of());
        windowReturns(OTHER_LEAGUE, List.of());
        noCorrectionCandidates();
        FixtureWindowSyncService service = service();

        service.syncWindow();
        service.syncWindow();

        verify(fixtureApiClient, times(2)).fixturesByLeagueSeasonRange(eq(LEAGUE), anyInt(), any(), any());
        verify(fixtureApiClient, times(1)).fixturesByLeagueSeasonRange(eq(OTHER_LEAGUE), anyInt(), any(), any());
    }

    @Test
    void aLeagueThatFailedIsAskedAgainOnTheNextRun() {
        enabledFor(LEAGUE);
        when(seasonRepository.findByLeague_ApiIdAndCurrentTrue(LEAGUE)).thenReturn(Optional.of(season()));
        when(fixtureApiClient.fixturesByLeagueSeasonRange(eq(LEAGUE), anyInt(), any(), any()))
                .thenThrow(new ApiFootballException("boom"))
                .thenReturn(List.of());
        noCorrectionCandidates();
        FixtureWindowSyncService service = service();

        service.syncWindow();
        service.syncWindow();

        verify(fixtureApiClient, times(2)).fixturesByLeagueSeasonRange(eq(LEAGUE), anyInt(), any(), any());
    }
}
