package com.fiply.predictions.internal;

import com.fiply.predictions.internal.domain.HistoryEntry;
import com.fiply.predictions.internal.domain.UserPrediction;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.predictions.internal.port.CompetitionPort;
import com.fiply.predictions.internal.port.CurrentUserPort;
import com.fiply.predictions.internal.port.FixturePort;
import com.fiply.predictions.internal.port.GroupContextPort;
import com.fiply.shared.game.CardsBucket;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Limit;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PredictionQueryServiceTest {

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
    CompetitionPort competitionPort;

    @Mock
    GroupContextPort groupContextPort;

    @Mock
    CurrentUserPort currentUserPort;

    private PredictionQueryService service() {
        return new PredictionQueryService(repository, fixturePort, competitionPort, groupContextPort, currentUserPort, new PredictionLock(CLOCK), CLOCK);
    }

    @Test
    void myPrediction_returnsBetsGroupsAndUnlockedBeforeKickoff() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(new FixturePort.FixtureView(FIXTURE, LEAGUE, 2026, NOW.plusHours(2), true, false)));
        when(currentUserPort.currentUserId()).thenReturn(USER_ID);
        when(repository.findByUserIdAndFixtureApiId(USER_ID, FIXTURE)).thenReturn(List.of(
                UserPrediction.exactScore(USER_ID, FIXTURE, 2, 1),
                UserPrediction.scorer(USER_ID, FIXTURE, 4003L),
                UserPrediction.cards(USER_ID, FIXTURE, CardsBucket.ONE_TO_FOUR)
        ));
        UUID groupId = UUID.randomUUID();
        when(groupContextPort.groupsForFixture(USER_ID, LEAGUE))
                .thenReturn(List.of(new GroupContextPort.GroupRef(groupId, "Ekipa z pracy")));

        MyPrediction result = service().myPrediction(FIXTURE);

        assertThat(result.locked()).isFalse();
        assertThat(result.exactScore()).isEqualTo(new MyPrediction.ExactScoreView(2, 1));
        assertThat(result.scorerPlayerId()).isEqualTo(4003L);
        assertThat(result.assistPlayerId()).isNull();
        assertThat(result.cardsBucket()).isEqualTo(CardsBucket.ONE_TO_FOUR);
        assertThat(result.groups()).containsExactly(new GroupContextPort.GroupRef(groupId, "Ekipa z pracy"));
    }

    @Test
    void myPrediction_lockedAfterKickoff() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(new FixturePort.FixtureView(FIXTURE, LEAGUE, 2026, NOW.minusMinutes(1), true, false)));
        when(currentUserPort.currentUserId()).thenReturn(USER_ID);
        when(repository.findByUserIdAndFixtureApiId(USER_ID, FIXTURE)).thenReturn(List.of());
        when(groupContextPort.groupsForFixture(USER_ID, LEAGUE)).thenReturn(List.of());

        MyPrediction result = service().myPrediction(FIXTURE);

        assertThat(result.locked()).isTrue();
        assertThat(result.exactScore()).isNull();
    }

    @Test
    void myPrediction_unknownFixture_throwsNotFound() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().myPrediction(FIXTURE))
                .isInstanceOf(FixtureNotFoundException.class);
    }

    @Test
    void history_withoutAnyBets_asksFootballNothing() {
        when(currentUserPort.currentUserId()).thenReturn(USER_ID);
        when(repository.findHistoryPage(USER_ID, true, 0L, true, 0, true, NOW, Limit.of(21))).thenReturn(List.of());

        PredictionHistory history = service().history(null, null, null, null, null);

        assertThat(history.rows()).isEmpty();
        assertThat(history.nextCursor()).isNull();
        verifyNoInteractions(fixturePort);
    }

    @Test
    void history_asksForOneMoreThanThePageAndHandsBackACursor() {
        when(currentUserPort.currentUserId()).thenReturn(USER_ID);
        when(repository.findHistoryPage(USER_ID, true, 0L, true, 0, true, NOW, Limit.of(3))).thenReturn(List.of(
                new HistoryEntry(903L, NOW.minusDays(1)),
                new HistoryEntry(902L, NOW.minusDays(2)),
                new HistoryEntry(901L, NOW.minusDays(3))));
        when(fixturePort.listFixtures(List.of(903L, 902L)))
                .thenReturn(List.of(playedFixture(903L, NOW.minusDays(1)),
                        playedFixture(902L, NOW.minusDays(2))));
        when(repository.findByUserIdAndFixtureApiIdIn(USER_ID, List.of(903L, 902L))).thenReturn(List.of(
                UserPrediction.exactScore(USER_ID, 903L, 2, 1),
                UserPrediction.exactScore(USER_ID, 902L, 0, 0),
                UserPrediction.scorer(USER_ID, 902L, 4003L)));

        PredictionHistory history = service().history(null, null, null, 2, null);

        assertThat(history.rows()).extracting(CompetitionFixture::fixtureId)
                .as("newest kickoff first, and only the page the caller asked for")
                .containsExactly(903L, 902L);
        assertThat(history.rows().getFirst().prediction().betsPlaced()).isEqualTo(1);
        assertThat(history.rows().get(1).prediction().betsPlaced())
                .as("every row carries my own summary, since these are matches I bet on")
                .isEqualTo(2);
        assertThat(history.nextCursor())
                .isEqualTo(NOW.minusDays(2).toInstant().toEpochMilli() + ":902");
        assertThat(history.rows().get(1).bets())
                .as("the row carries each market's bet, so the list needs no call per match")
                .extracting(PredictionResultView.BetResult::type)
                .containsExactly("EXACT_SCORE", "SCORER");
        assertThat(history.rows().get(1).viewerBets()).as("my own history compares with nobody").isNull();
    }

    @Test
    void history_startedOnly_asksForMatchesWhoseKickoffHasPassed() {
        when(currentUserPort.currentUserId()).thenReturn(USER_ID);
        when(repository.findHistoryPage(USER_ID, true, 0L, true, 0, false, NOW, Limit.of(21)))
                .thenReturn(List.of());

        assertThat(service().history(null, null, true, null, null).rows()).isEmpty();
        verify(repository).countHistoryMatches(USER_ID, true, 0L, true, 0, false, NOW);
    }

    @Test
    void history_matchWhoseBetsDisagreeOnKickoff_isStillListedOnce() {
        when(currentUserPort.currentUserId()).thenReturn(USER_ID);
        when(repository.findHistoryPage(USER_ID, true, 0L, true, 0, true, NOW, Limit.of(21))).thenReturn(List.of(
                new HistoryEntry(901L, NOW.minusDays(2)),
                new HistoryEntry(901L, NOW.minusDays(3))));
        when(fixturePort.listFixtures(List.of(901L)))
                .thenReturn(List.of(playedFixture(901L, NOW.minusDays(2))));
        when(repository.findByUserIdAndFixtureApiIdIn(USER_ID, List.of(901L))).thenReturn(List.of());

        PredictionHistory history = service().history(null, null, null, null, null);

        assertThat(history.rows()).extracting(CompetitionFixture::fixtureId)
                .as("a bet saved as the match was being moved must not double the row in history")
                .containsExactly(901L);
    }

    @Test
    void history_lastPageEndsWithoutACursor() {
        when(currentUserPort.currentUserId()).thenReturn(USER_ID);
        when(repository.findHistoryPage(USER_ID, true, 0L, true, 0, true, NOW, Limit.of(21)))
                .thenReturn(List.of(new HistoryEntry(901L, NOW.minusDays(3))));
        when(fixturePort.listFixtures(List.of(901L)))
                .thenReturn(List.of(playedFixture(901L, NOW.minusDays(3))));
        when(repository.findByUserIdAndFixtureApiIdIn(USER_ID, List.of(901L))).thenReturn(List.of(
                UserPrediction.exactScore(USER_ID, 901L, 0, 0)));

        assertThat(service().history(null, null, null, null, null).nextCursor()).isNull();
    }

    @Test
    void history_continuesFromTheCursorItIssued() {
        when(currentUserPort.currentUserId()).thenReturn(USER_ID);
        OffsetDateTime kickoff = NOW.minusDays(2);
        when(repository.findHistoryPageBefore(USER_ID, true, 0L, true, 0, true, NOW, kickoff, 902L, Limit.of(21)))
                .thenReturn(List.of(new HistoryEntry(901L, NOW.minusDays(3))));
        when(fixturePort.listFixtures(List.of(901L)))
                .thenReturn(List.of(playedFixture(901L, NOW.minusDays(3))));
        when(repository.findByUserIdAndFixtureApiIdIn(USER_ID, List.of(901L))).thenReturn(List.of());

        PredictionHistory history = service().history(null, null, null, null, kickoff.toInstant().toEpochMilli() + ":902");

        assertThat(history.rows()).extracting(CompetitionFixture::fixtureId).containsExactly(901L);
    }

    @Test
    void history_madeUpCursor_isRejected() {
        when(currentUserPort.currentUserId()).thenReturn(USER_ID);

        assertThatThrownBy(() -> service().history(null, null, null, null, "not-a-cursor"))
                .isInstanceOf(InvalidCursorException.class);

        verify(repository, never()).findHistoryPage(USER_ID, true, 0L, true, 0, true, NOW, Limit.of(21));
    }

    @Test
    void history_aPlayerWithoutBetsIsToldTheCursorIsWrongJustTheSame() {
        when(currentUserPort.currentUserId()).thenReturn(USER_ID);

        assertThatThrownBy(() -> service().history(null, null, null, null, "not-a-cursor"))
                .as("whether a request is valid cannot depend on how much the caller has bet")
                .isInstanceOf(InvalidCursorException.class);
    }

    @Test
    void history_aCursorNoCalendarCouldProduceIsRejectedBeforeItReachesPostgres() {
        when(currentUserPort.currentUserId()).thenReturn(USER_ID);

        assertThatThrownBy(() -> service().history(null, null, null, null, "99999999999999999:1"))
                .isInstanceOf(InvalidCursorException.class);
    }

    private static FixturePort.FixtureListItem playedFixture(long apiId, OffsetDateTime kickoffAt) {
        return new FixturePort.FixtureListItem(apiId, LEAGUE, kickoffAt, kickoffAt.toLocalDate(),
                FixturePort.FixtureState.FINISHED, null,
                new FixturePort.TeamRef(1L, "Home FC", "HOM", "home.png"),
                new FixturePort.TeamRef(2L, "Away FC", "AWA", "away.png"),
                2, 1, "Regular Season - 12", null, null, null, null);
    }
}
