package com.fiply.predictions.internal;

import com.fiply.predictions.internal.SavePredictionCommand.PlayerPick;
import com.fiply.predictions.internal.domain.PredictionResult;
import com.fiply.predictions.internal.domain.UserPrediction;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.predictions.internal.port.CurrentUserPort;
import com.fiply.predictions.internal.port.FixturePort;
import com.fiply.shared.game.BetType;
import com.fiply.shared.game.CardsBucket;
import com.fiply.shared.game.PredictionOutcome;
import org.junit.jupiter.api.Test;
import com.fiply.predictions.internal.port.UserDirectoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class PredictionCommandServiceTest {

    private static final long FIXTURE = 555L;
    private static final long LEAGUE = 1001L;
    private static final UUID USER_ID = UUID.randomUUID();
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-07-06T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW.toInstant(), ZoneOffset.UTC);

    @Mock
    UserPredictionRepository repository;

    @Mock
    FixturePort fixturePort;

    @Mock
    CurrentUserPort currentUserPort;

    @Mock
    UserDirectoryPort userDirectoryPort;

    @BeforeEach
    void everyPlayerHereHasChosenANickname() {
        lenient().when(userDirectoryPort.hasChosenNickname(any())).thenReturn(true);
    }

    private PredictionCommandService service() {
        return new PredictionCommandService(repository, fixturePort, currentUserPort, new PredictionLock(CLOCK),
                userDirectoryPort);
    }

    @Test
    void aPlayerStillOnTheGeneratedNicknameCannotBetBecauseTheBetWouldShowThemToOthers() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(openFixture()));
        when(currentUserPort.currentUserId()).thenReturn(USER_ID);
        when(userDirectoryPort.hasChosenNickname(USER_ID)).thenReturn(false);

        assertThatThrownBy(() -> service().savePrediction(FIXTURE, exactScoreOnly()))
                .isInstanceOf(NicknameRequiredException.class);
        verify(repository, never()).save(any());
    }

    private FixturePort.FixtureView openFixture() {
        return new FixturePort.FixtureView(FIXTURE, LEAGUE, 2026, NOW.plusHours(2), true, false);
    }

    private SavePredictionCommand exactScoreOnly() {
        return new SavePredictionCommand(2, 1, null, null, null);
    }

    @Test
    void savePrediction_persistsExactScore_whenNoneExists() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(openFixture()));
        when(currentUserPort.currentUserId()).thenReturn(USER_ID);
        when(repository.findByUserIdAndFixtureApiId(USER_ID, FIXTURE)).thenReturn(List.of());

        PredictionSummary summary = service().savePrediction(FIXTURE, exactScoreOnly());

        ArgumentCaptor<UserPrediction> saved = ArgumentCaptor.forClass(UserPrediction.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getPredictedHomeGoals()).isEqualTo(2);
        assertThat(saved.getValue().getPredictedAwayGoals()).isEqualTo(1);
        assertThat(summary.betsPlaced()).isEqualTo(1);
        assertThat(summary.betsTotal()).isEqualTo(4);
        assertThat(summary.exactScoreLabel()).isEqualTo("2:1");
    }

    @Test
    void savePrediction_lockedAfterKickoff_throwsConflict() {
        FixturePort.FixtureView kickedOff = new FixturePort.FixtureView(FIXTURE, LEAGUE, 2026, NOW.minusMinutes(1), true, false);
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(kickedOff));

        assertThatThrownBy(() -> service().savePrediction(FIXTURE, exactScoreOnly()))
                .isInstanceOf(PredictionLockedException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void savePrediction_notUpcoming_throwsConflict() {
        FixturePort.FixtureView notUpcoming = new FixturePort.FixtureView(FIXTURE, LEAGUE, 2026, NOW.plusHours(2), false, false);
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(notUpcoming));

        assertThatThrownBy(() -> service().savePrediction(FIXTURE, exactScoreOnly()))
                .isInstanceOf(PredictionLockedException.class);
    }

    @Test
    void savePrediction_unknownFixture_throwsNotFound() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().savePrediction(FIXTURE, exactScoreOnly()))
                .isInstanceOf(FixtureNotFoundException.class);
    }

    @Test
    void savePrediction_scorerOutsideSquad_throwsUnprocessable() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(openFixture()));
        when(fixturePort.squadPlayerApiIds(FIXTURE)).thenReturn(Set.of(1L, 2L, 3L));
        SavePredictionCommand command = new SavePredictionCommand(1, 0, new PlayerPick(999L), null, null);

        assertThatThrownBy(() -> service().savePrediction(FIXTURE, command))
                .isInstanceOf(InvalidPredictionException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void savePrediction_aScorerLeftOutOfTheLineUpCanBeSentBackUnchangedWithTheRestOfTheBets() {
        UserPrediction scorer = UserPrediction.scorer(USER_ID, FIXTURE, 999L);
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(openFixture()));
        when(currentUserPort.currentUserId()).thenReturn(USER_ID);
        when(repository.findByUserIdAndFixtureApiId(USER_ID, FIXTURE)).thenReturn(List.of(scorer));

        service().savePrediction(FIXTURE, new SavePredictionCommand(2, 1, new PlayerPick(999L), null, null));

        verify(fixturePort, never()).squadPlayerApiIds(FIXTURE);
        assertThat(scorer.getPredictedPlayerApiId()).isEqualTo(999L);
    }

    @Test
    void savePrediction_aScorerChangedToSomebodyOutsideTheLineUpIsRefused() {
        UserPrediction scorer = UserPrediction.scorer(USER_ID, FIXTURE, 999L);
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(openFixture()));
        when(currentUserPort.currentUserId()).thenReturn(USER_ID);
        when(repository.findByUserIdAndFixtureApiId(USER_ID, FIXTURE)).thenReturn(List.of(scorer));
        when(fixturePort.squadPlayerApiIds(FIXTURE)).thenReturn(Set.of(4001L));

        assertThatThrownBy(() -> service().savePrediction(FIXTURE, new SavePredictionCommand(null, null, new PlayerPick(998L), null,
                null)))
                .isInstanceOf(InvalidPredictionException.class);
        assertThat(scorer.getPredictedPlayerApiId()).isEqualTo(999L);
    }

    @Test
    void savePrediction_scorerWithoutExactScore_persistsOnlyTheScorer() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(openFixture()));
        when(fixturePort.squadPlayerApiIds(FIXTURE)).thenReturn(Set.of(4001L));
        when(currentUserPort.currentUserId()).thenReturn(USER_ID);
        when(repository.findByUserIdAndFixtureApiId(USER_ID, FIXTURE)).thenReturn(List.of());

        SavePredictionCommand command = new SavePredictionCommand(null, null, new PlayerPick(4001L), null, null);
        PredictionSummary summary = service().savePrediction(FIXTURE, command);

        ArgumentCaptor<UserPrediction> saved = ArgumentCaptor.forClass(UserPrediction.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getBetType()).isEqualTo(BetType.SCORER);
        assertThat(saved.getValue().getPredictedPlayerApiId()).isEqualTo(4001L);
        assertThat(summary.betsPlaced()).isEqualTo(1);
        assertThat(summary.exactScoreLabel()).isNull();
    }

    @Test
    void savePrediction_noScorerIsStoredAsAScorerBetWithoutAPlayerAndSkipsTheSquadCheck() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(openFixture()));
        when(currentUserPort.currentUserId()).thenReturn(USER_ID);
        when(repository.findByUserIdAndFixtureApiId(USER_ID, FIXTURE)).thenReturn(List.of());

        PredictionSummary summary = service().savePrediction(FIXTURE,
                new SavePredictionCommand(null, null, PlayerPick.NOBODY, PlayerPick.NOBODY, null));

        ArgumentCaptor<UserPrediction> saved = ArgumentCaptor.forClass(UserPrediction.class);
        verify(repository, times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(UserPrediction::getBetType)
                .containsExactly(BetType.SCORER, BetType.ASSIST);
        assertThat(saved.getAllValues()).allSatisfy(bet -> assertThat(bet.picksNobody()).isTrue());
        verify(fixturePort, never()).squadPlayerApiIds(FIXTURE);
        assertThat(summary.betsPlaced()).isEqualTo(2);
    }

    @Test
    void savePrediction_aPlayerAndNobodyReplaceEachOther() {
        UserPrediction scorer = UserPrediction.scorer(USER_ID, FIXTURE, 4001L);
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(openFixture()));
        when(currentUserPort.currentUserId()).thenReturn(USER_ID);
        when(repository.findByUserIdAndFixtureApiId(USER_ID, FIXTURE)).thenReturn(List.of(scorer));
        when(fixturePort.squadPlayerApiIds(FIXTURE)).thenReturn(Set.of(4001L, 4002L));

        service().savePrediction(FIXTURE, new SavePredictionCommand(null, null, PlayerPick.NOBODY, null, null));
        assertThat(scorer.picksNobody()).isTrue();

        service().savePrediction(FIXTURE, new SavePredictionCommand(null, null, new PlayerPick(4002L), null, null));
        assertThat(scorer.getPredictedPlayerApiId()).isEqualTo(4002L);
        verify(repository, never()).save(any());
    }

    @Test
    void savePrediction_omittedScore_keepsItBecauseABetCanBeChangedButNotWithdrawn() {
        UserPrediction exact = UserPrediction.exactScore(USER_ID, FIXTURE, 2, 1);
        UserPrediction cards = UserPrediction.cards(USER_ID, FIXTURE, CardsBucket.NONE);
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(openFixture()));
        when(currentUserPort.currentUserId()).thenReturn(USER_ID);
        when(repository.findByUserIdAndFixtureApiId(USER_ID, FIXTURE)).thenReturn(List.of(exact, cards));

        SavePredictionCommand command = new SavePredictionCommand(null, null, null, null, CardsBucket.FIVE_OR_MORE);
        PredictionSummary summary = service().savePrediction(FIXTURE, command);

        verify(repository, never()).delete(any());
        assertThat(exact.getPredictedHomeGoals()).isEqualTo(2);
        assertThat(cards.getPredictedCardsBucket()).isEqualTo(CardsBucket.FIVE_OR_MORE);
        assertThat(summary.betsPlaced()).as("the summary counts what is stored, not what was sent").isEqualTo(2);
        assertThat(summary.exactScoreLabel()).isEqualTo("2:1");
    }

    @Test
    void savePrediction_updatesWhatIsSentAndKeepsWhatIsNot() {
        UserPrediction exact = UserPrediction.exactScore(USER_ID, FIXTURE, 0, 0);
        UserPrediction scorer = UserPrediction.scorer(USER_ID, FIXTURE, 4001L);
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(openFixture()));
        when(currentUserPort.currentUserId()).thenReturn(USER_ID);
        when(repository.findByUserIdAndFixtureApiId(USER_ID, FIXTURE)).thenReturn(List.of(exact, scorer));

        SavePredictionCommand command = new SavePredictionCommand(3, 1, null, null, CardsBucket.FIVE_OR_MORE);
        PredictionSummary summary = service().savePrediction(FIXTURE, command);

        assertThat(exact.getPredictedHomeGoals()).isEqualTo(3);
        assertThat(exact.getPredictedAwayGoals()).isEqualTo(1);
        verify(repository, never()).delete(any());
        assertThat(scorer.getPredictedPlayerApiId()).isEqualTo(4001L);
        ArgumentCaptor<UserPrediction> saved = ArgumentCaptor.forClass(UserPrediction.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getPredictedCardsBucket()).isEqualTo(CardsBucket.FIVE_OR_MORE);
        assertThat(summary.betsPlaced()).isEqualTo(3);
    }

    @Test
    void betsHeldByAPostponementDoNotCarryOverOnceTheMatchIsOpenAgain() {
        UserPrediction voidedScore = UserPrediction.exactScore(USER_ID, FIXTURE, 0, 0);
        ReflectionTestUtils.setField(voidedScore, "heldAt", NOW);
        UserPrediction voidedCards = UserPrediction.cards(USER_ID, FIXTURE, CardsBucket.NONE);
        ReflectionTestUtils.setField(voidedCards, "heldAt", NOW);
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(openFixture()));
        when(currentUserPort.currentUserId()).thenReturn(USER_ID);
        when(repository.findByUserIdAndFixtureApiId(USER_ID, FIXTURE)).thenReturn(List.of(voidedScore, voidedCards));

        PredictionSummary summary = service().savePrediction(FIXTURE, exactScoreOnly());

        verify(repository).deleteAll(List.of(voidedScore, voidedCards));
        ArgumentCaptor<UserPrediction> saved = ArgumentCaptor.forClass(UserPrediction.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getPredictedHomeGoals()).isEqualTo(2);
        assertThat(summary.betsPlaced())
                .as("the player bets afresh; the held card bet is not kept just because it was left out")
                .isEqualTo(1);
    }
}
