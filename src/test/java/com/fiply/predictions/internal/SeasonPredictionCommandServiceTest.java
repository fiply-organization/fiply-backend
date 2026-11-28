package com.fiply.predictions.internal;

import com.fiply.predictions.internal.domain.UserPrediction;
import com.fiply.predictions.internal.domain.SeasonMarketResultRepository;
import com.fiply.predictions.internal.domain.SeasonMarketVoid;
import com.fiply.predictions.internal.domain.SeasonMarketVoidRepository;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.predictions.internal.port.CompetitionPort;
import com.fiply.predictions.internal.port.CurrentUserPort;
import com.fiply.shared.game.SeasonMarketType;
import org.junit.jupiter.api.Test;
import com.fiply.predictions.internal.port.UserDirectoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class SeasonPredictionCommandServiceTest {

    private static final long LEAGUE = 1001L;
    private static final UUID USER = UUID.randomUUID();
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-08-01T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW.toInstant(), ZoneOffset.UTC);

    @Mock
    UserPredictionRepository repository;

    @Mock
    SeasonMarketResultRepository resultRepository;

    @Mock
    SeasonMarketVoidRepository voidRepository;

    @Mock
    CompetitionPort competitionPort;

    @Mock
    CurrentUserPort currentUserPort;

    @Mock
    UserDirectoryPort userDirectoryPort;

    @Mock
    SeasonMarketUnlock unlock;

    @BeforeEach
    void everyPlayerHereHasChosenANickname() {
        lenient().when(userDirectoryPort.hasChosenNickname(any())).thenReturn(true);
    }

    private SeasonPredictionCommandService service() {
        return new SeasonPredictionCommandService(repository, resultRepository, voidRepository, competitionPort,
                currentUserPort,
                userDirectoryPort, CLOCK, unlock);
    }

    private void league(boolean started) {
        when(competitionPort.currentSeason(LEAGUE)).thenReturn(Optional.of(new CompetitionPort.SeasonView(
                2026, "26/27", started ? NOW.minusDays(1) : NOW.plusDays(7), true, true, false, false,
                null, null, false)));
    }

    private void cup() {
        when(competitionPort.currentSeason(LEAGUE)).thenReturn(Optional.of(new CompetitionPort.SeasonView(
                2026, "2026", NOW.plusDays(7), false, false, true, true, null, null, false)));
    }

    private void europeanLeaguePhase(boolean leaguePhaseStarted, boolean playOffsOver, OffsetDateTime bracketStartsAt) {
        when(competitionPort.currentSeason(LEAGUE)).thenReturn(Optional.of(new CompetitionPort.SeasonView(
                2026, "26/27", NOW.minusDays(40), true, false, false, true,
                leaguePhaseStarted ? NOW.minusDays(1) : NOW.plusDays(7), bracketStartsAt, playOffsOver)));
    }

    private void groupStage() {
        when(competitionPort.currentSeason(LEAGUE)).thenReturn(Optional.of(new CompetitionPort.SeasonView(
                2026, "2026", NOW.plusDays(7), false, false, false, false, null, null, false)));
    }

    private void teamsExist() {
        when(competitionPort.seasonTeamApiIds(LEAGUE)).thenReturn(Set.of(2001L));
    }

    private void playersExist() {
        when(competitionPort.seasonPlayerApiIds(LEAGUE)).thenReturn(Set.of(7001L));
    }

    private void candidatesExist() {
        teamsExist();
        playersExist();
    }

    private static SaveSeasonPicksCommand.Pick team(SeasonMarketType type, long teamApiId) {
        return new SaveSeasonPicksCommand.Pick(type, teamApiId, null);
    }

    private static SaveSeasonPicksCommand.Pick player(SeasonMarketType type, long playerApiId) {
        return new SaveSeasonPicksCommand.Pick(type, null, playerApiId);
    }

    @Test
    void storesEveryPickOfTheRequestInOneGo() {
        league(false);
        candidatesExist();
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(repository.findByUserIdAndLeagueApiIdAndSeasonYear(USER, LEAGUE, 2026)).thenReturn(List.of());

        SeasonPicksSummary summary = service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, 2001L),
                player(SeasonMarketType.TOP_SCORER, 7001L))));

        verify(repository, org.mockito.Mockito.times(2)).save(any(UserPrediction.class));
        assertThat(summary.betsPlaced()).isEqualTo(2);
        assertThat(summary.betsTotal()).isEqualTo(6);
        assertThat(summary.seasonLabel()).isEqualTo("26/27");
    }

    @Test
    void aCupOffersSixMarketsBecauseItIsDecidedInAFinalButRelegatesNobody() {
        cup();
        when(competitionPort.seasonPlayerApiIds(LEAGUE)).thenReturn(Set.of(7001L));
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(repository.findByUserIdAndLeagueApiIdAndSeasonYear(USER, LEAGUE, 2026)).thenReturn(List.of());

        SeasonPicksSummary summary = service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                player(SeasonMarketType.TOP_SCORER, 7001L))));

        assertThat(summary.betsTotal()).isEqualTo(6);
    }

    @Test
    void theRunnerUpIsPickableWhereverTheWinnerIs() {
        cup();
        teamsExist();
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(repository.findByUserIdAndLeagueApiIdAndSeasonYear(USER, LEAGUE, 2026)).thenReturn(List.of());

        SeasonPicksSummary summary = service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.RUNNER_UP, 2001L))));

        assertThat(summary.betsPlaced()).isEqualTo(1);
        verify(repository).save(any(UserPrediction.class));
    }

    @Test
    void theQualifiersDoNotCloseTheLeaguePhaseMarkets() {
        europeanLeaguePhase(false, false, null);
        teamsExist();
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(repository.findByUserIdAndLeagueApiIdAndSeasonYear(USER, LEAGUE, 2026)).thenReturn(List.of());

        SeasonPicksSummary summary = service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.LEAGUE_PHASE_WINNER, 2001L))));

        assertThat(summary.betsTotal())
                .as("the two ends of the league phase and the four player markets count; the two final "
                        + "markets do not until they open")
                .isEqualTo(6);
        verify(repository).save(any(UserPrediction.class));
    }

    @Test
    void theFinalMarketsTakeNoPicksBeforeThePlayOffsAreOver() {
        europeanLeaguePhase(true, false, null);

        assertThatThrownBy(() -> service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, 2001L)))))
                .as("nobody knows yet who is still in, so the question cannot be asked")
                .isInstanceOf(SeasonMarketNotOpenException.class);

        verify(repository, never()).save(any());
    }

    @Test
    void theFinalMarketsOpenAfterThePlayOffsAndStayOpenUntilTheLastSixteen() {
        europeanLeaguePhase(true, true, NOW.plusDays(20));
        teamsExist();
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(repository.findByUserIdAndLeagueApiIdAndSeasonYear(USER, LEAGUE, 2026)).thenReturn(List.of());

        SeasonPicksSummary summary = service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, 2001L))));

        assertThat(summary.betsTotal())
                .as("after the play-offs all eight markets count, closed ones included, so a card that "
                        + "missed the league-phase deadline reads 1 of 8 rather than hiding the miss")
                .isEqualTo(8);
        verify(repository).save(any(UserPrediction.class));
    }

    @Test
    void theFinalMarketsCloseAtTheFirstWhistleOfTheLastSixteen() {
        europeanLeaguePhase(true, true, NOW.minusHours(1));

        assertThatThrownBy(() -> service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, 2001L)))))
                .isInstanceOf(SeasonMarketClosedException.class);
    }

    @Test
    void theLeaguePhaseMarketsCloseWhenTheLeaguePhaseStarts() {
        europeanLeaguePhase(true, false, null);

        assertThatThrownBy(() -> service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.LEAGUE_PHASE_WINNER, 2001L)))))
                .as("the table markets close at the league phase's first whistle, not at the qualifiers'")
                .isInstanceOf(SeasonMarketClosedException.class);

        verify(repository, never()).save(any());
    }

    @Test
    void aPlainLeagueDoesNotAskAboutSecondPlace() {
        league(false);

        assertThatThrownBy(() -> service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.RUNNER_UP, 2001L)))))
                .as("second place is a question about a final, and a league does not play one")
                .isInstanceOf(InvalidPredictionException.class)
                .hasMessageContaining("not offered");

        verify(repository, never()).save(any());
    }

    @Test
    void oneClubCannotBeBothTheWinnerAndTheRunnerUp() {
        cup();

        assertThatThrownBy(() -> service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, 2001L),
                team(SeasonMarketType.RUNNER_UP, 2001L)))))
                .as("nobody wins the final and loses it")
                .isInstanceOf(InvalidPredictionException.class)
                .hasMessageContaining("cannot both name team");

        verify(repository, never()).save(any());
    }

    @Test
    void theSameClubMayTopTheLeaguePhaseAndWinTheWholeThing() {
        europeanLeaguePhase(true, true, NOW.plusDays(20));
        teamsExist();
        when(currentUserPort.currentUserId()).thenReturn(USER);
        UserPrediction august = UserPrediction.seasonTeamPick(
                USER, LEAGUE, 2026, SeasonMarketType.LEAGUE_PHASE_WINNER, 2001L);
        when(repository.findByUserIdAndLeagueApiIdAndSeasonYear(USER, LEAGUE, 2026)).thenReturn(List.of(august));

        SeasonPicksSummary summary = service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, 2001L))));

        assertThat(summary.betsPlaced())
                .as("topping the table and lifting the trophy is one club's ordinary season, not a contradiction")
                .isEqualTo(2);
    }

    @Test
    void theRunnerUpMarketIsRejectedForAGroupStage() {
        groupStage();

        assertThatThrownBy(() -> service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.RUNNER_UP, 2001L)))))
                .as("second of a group is not second of anything")
                .isInstanceOf(InvalidPredictionException.class)
                .hasMessageContaining("not offered");

        verify(repository, never()).save(any());
    }

    @Test
    void aCupWinnerIsPickableEvenThoughACupPublishesNoTable() {
        cup();
        teamsExist();
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(repository.findByUserIdAndLeagueApiIdAndSeasonYear(USER, LEAGUE, 2026)).thenReturn(List.of());

        SeasonPicksSummary summary = service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, 2001L))));

        assertThat(summary.betsPlaced()).isEqualTo(1);
        verify(repository).save(any(UserPrediction.class));
    }

    @Test
    void theRelegationMarketIsRejectedForACup() {
        cup();

        assertThatThrownBy(() -> service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.WORST_RELEGATED, 2001L)))))
                .isInstanceOf(InvalidPredictionException.class)
                .hasMessageContaining("not offered");

        verify(repository, never()).save(any());
    }

    @Test
    void aGroupStageOffersOnlyThePlayerMarkets() {
        groupStage();

        assertThatThrownBy(() -> service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, 2001L)))))
                .as("rank restarts in every group, so the top of a group is not the winner of anything")
                .isInstanceOf(InvalidPredictionException.class)
                .hasMessageContaining("not offered");

        verify(repository, never()).save(any());
    }

    @Test
    void theUnlockLetsAPlayerPickAfterTheSeasonHasStarted() {
        league(true);
        teamsExist();
        when(unlock.isOn()).thenReturn(true);
        when(competitionPort.finishedSeasonOutcome(LEAGUE, 2026)).thenReturn(Optional.empty());
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(repository.findByUserIdAndLeagueApiIdAndSeasonYear(USER, LEAGUE, 2026)).thenReturn(List.of());
        when(repository.save(any(UserPrediction.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, 2001L))));

        verify(repository).save(any(UserPrediction.class));
    }

    @Test
    void theUnlockDoesNotReopenASeasonWhoseLastFixtureIsPlayed() {
        league(true);
        when(unlock.isOn()).thenReturn(true);
        when(competitionPort.finishedSeasonOutcome(LEAGUE, 2026)).thenReturn(Optional.of(
                new CompetitionPort.SeasonOutcomeView(Map.of(), false, NOW.toLocalDate())));

        assertThatThrownBy(() -> service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, 2001L)))))
                .isInstanceOf(SeasonMarketClosedException.class);

        verify(repository, never()).save(any());
    }

    @Test
    void theUnlockDoesNotReopenAResolvedMarket() {
        league(true);
        when(voidRepository.findByLeagueApiIdAndSeasonYear(LEAGUE, 2026)).thenReturn(List.of(
                SeasonMarketVoid.of(LEAGUE, 2026, SeasonMarketType.COMPETITION_WINNER, NOW)));

        assertThatThrownBy(() -> service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, 2001L)))))
                .isInstanceOf(SeasonMarketClosedException.class);

        verify(repository, never()).save(any());
    }

    @Test
    void onceTheSeasonHasStartedNothingCanBePicked() {
        league(true);

        assertThatThrownBy(() -> service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, 2001L)))))
                .isInstanceOf(SeasonMarketClosedException.class);

        verify(repository, never()).save(any());
    }

    @Test
    void oneClosedOrInvalidPickRejectsTheWholeRequest() {
        league(false);
        candidatesExist();

        assertThatThrownBy(() -> service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, 2001L),
                player(SeasonMarketType.TOP_SCORER, 9999L)))))
                .isInstanceOf(InvalidPredictionException.class)
                .hasMessageContaining("does not play this season");

        verify(repository, never()).save(any());
    }

    @Test
    void anEmptyListNeverWipesEverything() {
        league(false);

        assertThatThrownBy(() -> service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of())))
                .isInstanceOf(InvalidPredictionException.class);

        verify(repository, never()).delete(any());
    }

    @Test
    void repeatingAMarketInOneRequestIsRejected() {
        league(false);

        assertThatThrownBy(() -> service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, 2001L),
                team(SeasonMarketType.COMPETITION_WINNER, 2002L)))))
                .isInstanceOf(InvalidPredictionException.class)
                .hasMessageContaining("twice");
    }

    @Test
    void aMarketLeftOutOfTheRequestKeepsItsPick() {
        league(false);
        teamsExist();
        when(currentUserPort.currentUserId()).thenReturn(USER);
        UserPrediction kept = UserPrediction.seasonPlayerPick(
                USER, LEAGUE, 2026, SeasonMarketType.TOP_ASSISTS, 7001L);
        when(repository.findByUserIdAndLeagueApiIdAndSeasonYear(USER, LEAGUE, 2026)).thenReturn(List.of(kept));

        SeasonPicksSummary summary = service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, 2001L))));

        verify(repository, never()).delete(any());
        assertThat(summary.betsPlaced()).as("both picks are on the card").isEqualTo(2);
    }

    @Test
    void savingTheFinalsMarketsLaterLeavesThePicksOnMarketsThatAlreadyClosed() {
        europeanLeaguePhase(true, true, NOW.plusDays(30));
        teamsExist();
        when(currentUserPort.currentUserId()).thenReturn(USER);
        UserPrediction august = UserPrediction.seasonTeamPick(
                USER, LEAGUE, 2026, SeasonMarketType.LEAGUE_PHASE_WINNER, 2001L);
        when(repository.findByUserIdAndLeagueApiIdAndSeasonYear(USER, LEAGUE, 2026)).thenReturn(List.of(august));

        service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, 2001L))));

        verify(repository, never()).delete(any());
    }

    @Test
    void aPickKeptFromAnEarlierSaveStillCountsAgainstAContradiction() {
        league(false);
        when(currentUserPort.currentUserId()).thenReturn(USER);
        UserPrediction winner = UserPrediction.seasonTeamPick(
                USER, LEAGUE, 2026, SeasonMarketType.COMPETITION_WINNER, 2001L);
        when(repository.findByUserIdAndLeagueApiIdAndSeasonYear(USER, LEAGUE, 2026)).thenReturn(List.of(winner));

        assertThatThrownBy(() -> service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.WORST_RELEGATED, 2001L)))))
                .as("the champion from yesterday's save cannot be relegated in today's")
                .isInstanceOf(InvalidPredictionException.class);
    }

    @Test
    void anExistingPickIsUpdatedRatherThanDuplicated() {
        league(false);
        teamsExist();
        when(currentUserPort.currentUserId()).thenReturn(USER);
        UserPrediction current = UserPrediction.seasonTeamPick(
                USER, LEAGUE, 2026, SeasonMarketType.COMPETITION_WINNER, 2002L);
        when(repository.findByUserIdAndLeagueApiIdAndSeasonYear(USER, LEAGUE, 2026)).thenReturn(List.of(current));

        service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, 2001L))));

        verify(repository, never()).save(any());
        assertThat(current.getPredictedTeamApiId()).isEqualTo(2001L);
    }

    @Test
    void unknownCompetitionIsReportedAsNotFound() {
        when(competitionPort.currentSeason(LEAGUE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().savePicks(LEAGUE, new SaveSeasonPicksCommand(List.of(
                team(SeasonMarketType.COMPETITION_WINNER, 2001L)))))
                .isInstanceOf(CompetitionNotFoundException.class);
    }
}
